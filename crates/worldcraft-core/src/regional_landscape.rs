//! Seeded geomorphology shared by exploration and offline tools.
use crate::{
    config::{MAX_WORLD_COORD, REGIONAL_GENERATOR_VERSION},
    macro_oracle::{MacroOracleError, TectonicClimateOracle},
    region_cache::{RegionCache, RegionCacheKey},
    terrain_region::{
        RegionConfig, RegionCoord, TerrainPoint, TerrainRegion, TerrainRegionError,
        REGION_PADDING_M, REGION_SIZE_M,
    },
    GeneratorSettings,
};
use std::{
    collections::VecDeque,
    path::PathBuf,
    sync::{Arc, Mutex, MutexGuard, OnceLock},
};

const RESIDENT_REGIONS: usize = 4;

pub struct RegionalLandscape {
    settings: GeneratorSettings,
    oracle: TectonicClimateOracle,
    disk: OnceLock<RegionCache>,
    resident: Mutex<VecDeque<Arc<TerrainRegion>>>,
    bake_lock: Mutex<()>,
}

impl std::fmt::Debug for RegionalLandscape {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        f.debug_struct("RegionalLandscape")
            .field("seed", &self.settings.seed)
            .finish_non_exhaustive()
    }
}

fn lock<T>(mutex: &Mutex<T>) -> MutexGuard<'_, T> {
    mutex.lock().unwrap_or_else(|error| error.into_inner())
}

impl RegionalLandscape {
    pub fn new(settings: &GeneratorSettings) -> Result<Self, MacroOracleError> {
        Ok(Self {
            settings: settings.clone(),
            oracle: TectonicClimateOracle::with_settings(settings)?,
            disk: OnceLock::new(),
            resident: Mutex::new(VecDeque::new()),
            bake_lock: Mutex::new(()),
        })
    }

    pub fn set_cache_dir(&self, directory: PathBuf) {
        let _ = self.disk.set(RegionCache::new(directory));
    }

    fn cached(&self, matches: impl Fn(&TerrainRegion) -> bool) -> Option<Arc<TerrainRegion>> {
        let mut regions = lock(&self.resident);
        let index = regions.iter().position(|region| matches(region))?;
        if index == 0 {
            return regions.front().cloned();
        }
        let region = regions.remove(index)?;
        regions.push_front(Arc::clone(&region));
        Some(region)
    }

    pub fn region(&self, coord: RegionCoord) -> Result<Arc<TerrainRegion>, TerrainRegionError> {
        let same_coord = |region: &TerrainRegion| region.coord == coord;
        if let Some(region) = self.cached(same_coord) {
            return Ok(region);
        }
        // A bake or disk I/O must never hold the lock used by movement queries.
        let _single_bake = lock(&self.bake_lock);
        if let Some(region) = self.cached(same_coord) {
            return Ok(region);
        }
        let config = RegionConfig::default();
        let key = RegionCacheKey {
            seed: self.settings.seed,
            settings_hash: self.settings.fingerprint(),
            generator_version: REGIONAL_GENERATOR_VERSION,
            coord,
        };
        let disk = self.disk.get();
        let stored = disk
            .and_then(|cache| cache.load(key))
            .filter(|region| region.spacing_m == config.spacing_m);
        let baked = match stored {
            Some(region) => region,
            None => {
                let region = TerrainRegion::bake(&self.oracle, self.settings.seed, coord, config)?;
                if let Some(cache) = disk {
                    // A read-only or full cache must never stop exploration.
                    let _ = cache.store(key, &region);
                }
                region
            }
        };
        let region = Arc::new(baked);
        let mut resident = lock(&self.resident);
        resident.truncate(RESIDENT_REGIONS - 1);
        resident.push_front(Arc::clone(&region));
        Ok(region)
    }

    pub fn estimated_elevation(&self, x: f64, z: f64) -> f64 {
        f64::from(self.oracle.elevation_at(x, z)) + self.settings.sea_level
    }

    pub fn preview(&self, x: f64, z: f64) -> TerrainPoint {
        let point = self.oracle.sample_at(x, z);
        TerrainPoint {
            height_m: f64::from(point.elevation_m) + self.settings.sea_level,
            temperature_c: f64::from(point.temperature_c),
            precipitation_mm: f64::from(point.precipitation_mm),
        }
    }

    pub fn sample(&self, x: f64, z: f64) -> TerrainPoint {
        self.sample_region(x, z)
            .and_then(|region| region.sample(x, z))
            .map(|point| self.absolute_height(point))
            .unwrap_or_else(|| self.preview(x, z))
    }

    pub(crate) fn height(&self, x: f64, z: f64) -> f64 {
        self.sample_region(x, z)
            .and_then(|region| region.height_at(x, z))
            .map_or_else(
                || self.estimated_elevation(x, z),
                |h| h + self.settings.sea_level,
            )
    }

    pub(crate) fn resident_height(&self, x: f64, z: f64) -> Option<f64> {
        Some(self.cached_for_point(x, z)?.height_at(x, z)? + self.settings.sea_level)
    }

    fn sample_region(&self, x: f64, z: f64) -> Option<Arc<TerrainRegion>> {
        self.cached_for_point(x, z)
            .or_else(|| self.region(RegionCoord::at(x, z)).ok())
    }

    fn cached_for_point(&self, x: f64, z: f64) -> Option<Arc<TerrainRegion>> {
        const EDGE: f64 = MAX_WORLD_COORD - 2.0 * (REGION_SIZE_M + REGION_PADDING_M) as f64;
        if x.abs().max(z.abs()) > EDGE {
            let owner = RegionCoord::at(x, z);
            return self.cached(|region| region.coord == owner);
        }
        // The inner half of the padding lies beyond the dependency radius of
        // detail and thermal transport, so it agrees with its neighbor's core.
        self.cached(|region| {
            [x, z]
                .into_iter()
                .zip(region.origin_m)
                .all(|(point, origin)| {
                    let offset = point - origin as f64;
                    let margin = REGION_PADDING_M as f64 * 0.5;
                    offset >= margin && offset < REGION_SIZE_M as f64 + 3.0 * margin
                })
        })
    }

    fn absolute_height(&self, mut point: TerrainPoint) -> TerrainPoint {
        point.height_m += self.settings.sea_level;
        point
    }
}
