//! Orthographic views of the same procedural branches and foliage used nearby.
use std::f32::consts::TAU;
use worldcraft_core::{mesh::MeshData, trees};

const WIDTH: usize = 96;
const HEIGHT: usize = 112;
const VIEWS: usize = 8;
pub const ATLAS_WIDTH: usize = WIDTH * VIEWS;
pub const ATLAS_HEIGHT: usize = HEIGHT * trees::HEIGHTS.len();

pub struct Impostors {
    pub pixels: Vec<u8>,
    pub sizes: [[f32; 2]; trees::HEIGHTS.len()],
}

pub fn bake(seed: u64, leaves: &[u8]) -> Impostors {
    let mut result = Impostors {
        pixels: vec![0; ATLAS_WIDTH * ATLAS_HEIGHT * 4],
        sizes: [[0.0; 2]; trees::HEIGHTS.len()],
    };
    for family in 0..trees::HEIGHTS.len() {
        let (wood, crown) = trees::meshes(seed, family, 0, true);
        let (radius, height) = wood
            .positions
            .iter()
            .chain(&crown.positions)
            .fold((0.0_f32, 0.0_f32), |(r, h), &[x, y, z]| {
                (r.max(x.hypot(z)), h.max(y))
            });
        let size = [radius * 2.16, height * 1.06];
        result.sizes[family] = size;
        let mut depth = vec![f32::NEG_INFINITY; WIDTH * HEIGHT];
        for view in 0..VIEWS {
            depth.fill(f32::NEG_INFINITY);
            let (sin, cos) = (view as f32 * TAU / VIEWS as f32).sin_cos();
            let mut camera = Raster {
                pixels: &mut result.pixels,
                depth: &mut depth,
                tile: [view * WIDTH, family * HEIGHT],
                rotation: [sin, cos],
                size,
            };
            camera.draw(&wood, None, false);
            camera.draw(&crown, Some(leaves), family == 2);
        }
    }
    result
}

struct Raster<'a> {
    pixels: &'a mut [u8],
    depth: &'a mut [f32],
    tile: [usize; 2],
    rotation: [f32; 2],
    size: [f32; 2],
}

fn edge(a: [f32; 3], b: [f32; 3], x: f32, y: f32) -> f32 {
    (b[0] - a[0]) * (y - a[1]) - (b[1] - a[1]) * (x - a[0])
}

impl Raster<'_> {
    fn draw(&mut self, mesh: &MeshData, foliage: Option<&[u8]>, palm: bool) {
        let [sin, cos] = self.rotation;
        let projected: Vec<_> = mesh
            .positions
            .iter()
            .map(|&[x, y, z]| {
                [
                    (0.5 + (x * cos - z * sin) / self.size[0]) * WIDTH as f32,
                    (0.98 - y / self.size[1] * 0.96) * HEIGHT as f32,
                    x * sin + z * cos,
                ]
            })
            .collect();
        for triangle in mesh.indices.chunks_exact(3) {
            let indices = [triangle[0], triangle[1], triangle[2]].map(|i| i as usize);
            let [a, b, c] = indices.map(|i| projected[i]);
            let area = edge(a, b, c[0], c[1]);
            if area.abs() < 0.001 {
                continue;
            }
            let bounds = |axis: usize, size: usize| {
                let lo = a[axis].min(b[axis]).min(c[axis]).floor().max(1.0) as usize;
                let hi = (a[axis].max(b[axis]).max(c[axis]).ceil() as usize).min(size - 2);
                lo..=hi
            };
            let area = area.recip();
            for y in bounds(1, HEIGHT) {
                for x in bounds(0, WIDTH) {
                    let dx = x as f32 + 0.5;
                    let dy = y as f32 + 0.5;
                    let weights = [edge(b, c, dx, dy), edge(c, a, dx, dy), edge(a, b, dx, dy)]
                        .map(|w| w * area);
                    if weights.iter().any(|&w| w < 0.0) {
                        continue;
                    }
                    let depth = a[2] * weights[0] + b[2] * weights[1] + c[2] * weights[2];
                    let index = y * WIDTH + x;
                    if depth <= self.depth[index] {
                        continue;
                    }
                    let interpolate = |values: [f32; 3]| {
                        values[0] * weights[0] + values[1] * weights[1] + values[2] * weights[2]
                    };
                    let colour = if let Some(texture) = foliage.filter(|_| !palm) {
                        let [w, h] = trees::ATLAS_SIZE;
                        let u = (interpolate(indices.map(|i| mesh.uv[i][0])) * w as f32) as usize;
                        let v = (interpolate(indices.map(|i| mesh.uv[i][1])) * h as f32) as usize;
                        let at = (v.min(h - 1) * w + u.min(w - 1)) * 4;
                        if texture[at + 3] < 78 {
                            continue;
                        }
                        [texture[at], texture[at + 2]]
                    } else if palm {
                        [156, 255]
                    } else {
                        [103, 0]
                    };
                    let shade = interpolate(indices.map(|i| mesh.colors[i][0])).clamp(0.0, 1.0);
                    self.depth[index] = depth;
                    let out = ((y + self.tile[1]) * ATLAS_WIDTH + x + self.tile[0]) * 4;
                    self.pixels[out..out + 4].copy_from_slice(&[
                        colour[0],
                        (shade * 255.0) as u8,
                        colour[1],
                        255,
                    ]);
                }
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn baked_views_have_trunks_and_canopies_for_all_five_families() {
        let atlas = bake(42, &trees::foliage_atlas(42));
        for (family, [width, height]) in atlas.sizes.into_iter().enumerate() {
            assert!(width > 1.0 && height > 1.0);
            for view in 0..VIEWS {
                let pixels = (0..HEIGHT).flat_map(|y| {
                    let start = ((family * HEIGHT + y) * ATLAS_WIDTH + WIDTH * view) * 4;
                    atlas.pixels[start..start + WIDTH * 4].chunks_exact(4)
                });
                let (branches, leaves) = pixels.fold((0, 0), |(branches, leaves), pixel| {
                    (
                        branches + usize::from(pixel[3] > 0 && pixel[2] < 30),
                        leaves + usize::from(pixel[3] > 0 && pixel[2] > 160),
                    )
                });
                assert!(
                    branches > 25 && leaves > 80,
                    "family {family}, angle {view}"
                );
            }
        }
    }
}
