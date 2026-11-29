//! Bounded geometry snapshot for the progressive lighting preview.
use std::collections::BTreeMap;
use worldcraft_core::{
    generation::unit, ground_cover, lakes, mesh, scatter::scatter, scatter::Species, trees, vista,
    ChunkCoord, ChunkKey, Generator, MeshData, Preset, CHUNK_SIZE,
};

const DIFFUSE: f32 = 0.0;
const LEAF: f32 = 1.0;
const GRASS: f32 = 2.0;
const WATER: f32 = 3.0;
const BARK: f32 = 4.0;

#[derive(Clone, Copy)]
struct Triangle {
    positions: [[f32; 3]; 3],
    normals: [f32; 3],
    uvs: [[f32; 2]; 3],
    material: [f32; 4],
}

pub struct TraceScene {
    pub origin: [f64; 2],
    pub triangles: Vec<u8>,
    pub nodes: Vec<u8>,
    pub vertices: Vec<u8>,
}

fn append_mesh(
    triangles: &mut Vec<Triangle>,
    mesh: &MeshData,
    transform: impl Fn([f32; 3]) -> [f32; 3],
    colour: Option<[f32; 3]>,
    kind: f32,
) {
    let transformed: Vec<_> = mesh.positions.iter().copied().map(transform).collect();
    for tri in mesh.indices.chunks_exact(3) {
        let indices = [tri[0], tri[1], tri[2]].map(|i| i as usize);
        let rgb = colour.unwrap_or_else(|| {
            std::array::from_fn(|i| {
                (mesh.colors[indices[0]][i]
                    + mesh.colors[indices[1]][i]
                    + mesh.colors[indices[2]][i])
                    / 3.0
            })
        });
        triangles.push(Triangle {
            positions: indices.map(|i| transformed[i]),
            normals: if kind == DIFFUSE {
                indices.map(|i| pack_terrain_normal(mesh.normals[i]))
            } else {
                [0.0; 3]
            },
            uvs: indices.map(|i| mesh.uv[i]),
            material: [rgb[0], rgb[1], rgb[2], kind],
        });
    }
}

fn pack_terrain_normal([x, y, z]: [f32; 3]) -> f32 {
    // Terrain normals face upward. Two 12-bit channels fit exactly in one float.
    let sum = (x.abs() + y.abs() + z.abs()).max(0.001);
    let encode = |v: f32| ((v / sum * 0.5 + 0.5) * 4095.0).round() as u32;
    (encode(x) + 4096 * encode(z)) as f32
}

fn surface(triangles: &mut Vec<Triangle>, vertices: [[f32; 3]; 4], material: [f32; 4]) {
    for [a, b, c] in [[0, 2, 1], [1, 2, 3]] {
        triangles.push(Triangle {
            positions: [vertices[a], vertices[b], vertices[c]],
            normals: [0.0; 3],
            uvs: [[0.0; 2]; 3],
            material,
        });
    }
}

pub fn build(generator: &Generator, eye: [f64; 2], hardware: bool) -> TraceScene {
    let center = ChunkCoord::at(eye[0], eye[1]);
    let origin = center.origin();
    let settings = generator.settings();
    let mut triangles = Vec::new();
    let mut nearby = Vec::new();
    for z in center.z - 1..=center.z + 1 {
        for x in center.x - 1..=center.x + 1 {
            let coord = ChunkCoord { x, z };
            let [ox, oz] = coord.origin();
            let offset = [(ox - origin[0]) as f32, (oz - origin[1]) as f32];
            let patch = mesh::build_habitat_mesh(
                generator,
                ChunkKey {
                    coord,
                    lod: 0,
                    edges: [0; 4],
                    revision: 0,
                },
            );
            append_mesh(
                &mut triangles,
                &patch,
                |[x, y, z]| [x + offset[0], y, z + offset[1]],
                None,
                DIFFUSE,
            );
            for instance in scatter(generator, coord, 1) {
                let [x, _, z] = instance.position;
                let distance = (x - eye[0]).powi(2) + (z - eye[1]).powi(2);
                if distance < 120.0_f64.powi(2) && Species::TREES.contains(&instance.species) {
                    nearby.push((distance, instance));
                }
            }
            let nearest_x = eye[0].clamp(ox, ox + CHUNK_SIZE);
            let nearest_z = eye[1].clamp(oz, oz + CHUNK_SIZE);
            if (nearest_x - eye[0]).hypot(nearest_z - eye[1]) <= 17.0 {
                for (prop, dry) in ground_cover::grass(generator, coord, 0, &patch)
                    .into_iter()
                    .flatten()
                {
                    let [x, y, z] = prop.local;
                    let dx = ox + f64::from(x) - eye[0];
                    let dz = oz + f64::from(z) - eye[1];
                    if dx * dx + dz * dz > 17.0_f64.powi(2) {
                        continue;
                    }
                    let pixel = |salt| {
                        unit(
                            settings.seed ^ salt,
                            (dx * 1024.0) as i64,
                            (dz * 1024.0) as i64,
                        ) as f32
                    };
                    for blade in 0..10 {
                        let r = pixel(0x61 + blade);
                        let angle = prop.yaw + blade as f32 * 2.39996;
                        let (sin, cos) = angle.sin_cos();
                        let width = 0.005 + 0.006 * r;
                        let x = x + offset[0] + cos * r * 0.45;
                        let z = z + offset[1] + sin * r * 0.45;
                        let base = [x - sin * width, y - 0.02, z + cos * width];
                        let tip = [
                            x + cos * 0.13,
                            y + (0.23 + 0.41 * r) * prop.scale,
                            z + sin * 0.13,
                        ];
                        triangles.push(Triangle {
                            positions: [base, [x + sin * width, y - 0.02, z - cos * width], tip],
                            normals: [0.0; 3],
                            uvs: [[0.0; 2]; 3],
                            material: [
                                0.13 + 0.09 * dry,
                                0.21 + 0.03 * r,
                                0.027 + 0.028 * dry,
                                GRASS,
                            ],
                        });
                    }
                }
            }
        }
    }
    let outside = vista::build_habitat_vista(generator, center, 1, 2600.0);
    append_mesh(&mut triangles, &outside, |p| p, None, DIFFUSE);
    nearby.sort_by(|a, b| a.0.total_cmp(&b.0));
    let mut prototypes = BTreeMap::new();
    let mut matrix = Vec::with_capacity(16);
    const LEAVES: [[f32; 3]; 5] = [
        [0.10, 0.17, 0.030],
        [0.046, 0.093, 0.022],
        [0.095, 0.18, 0.024],
        [0.100, 0.185, 0.029],
        [0.124, 0.186, 0.050],
    ];
    for (distance, instance) in nearby.into_iter().take(44) {
        let family = Species::TREES
            .iter()
            .position(|&tree| tree == instance.species)
            .unwrap();
        let [x, y, z] = instance.position;
        let shape = trees::shape(trees::recipe(settings.seed, family, x, z));
        let coarse = distance > 28.0_f64.powi(2);
        let (trunk, crown) = prototypes
            .entry((family, shape.prototype, coarse))
            .or_insert_with(|| trees::meshes(settings.seed, family, shape.prototype, coarse));
        matrix.clear();
        super::instance_transform(
            &mut matrix,
            [(x - origin[0]) as f32, y as f32, (z - origin[1]) as f32],
            [0.0, 1.0, 0.0],
            instance.scale,
            instance.yaw,
            shape.prototype,
            Some(shape),
        );
        let transform = |p: [f32; 3]| {
            std::array::from_fn(|row| {
                matrix[row * 4] * p[0]
                    + matrix[row * 4 + 1] * p[1]
                    + matrix[row * 4 + 2] * p[2]
                    + matrix[row * 4 + 3]
            })
        };
        let bark = if family == 3 {
            [0.38, 0.36, 0.28]
        } else {
            [0.109, 0.077, 0.042]
        };
        append_mesh(&mut triangles, trunk, transform, Some(bark), BARK);
        append_mesh(
            &mut triangles,
            crown,
            transform,
            Some(LEAVES[family]),
            if family == 2 { GRASS } else { LEAF },
        );
    }
    let height = settings.sea_level as f32 - 0.025;
    surface(
        &mut triangles,
        [
            [-5000.0, height, -5000.0],
            [5000.0, height, -5000.0],
            [-5000.0, height, 5000.0],
            [5000.0, height, 5000.0],
        ],
        [0.94, 0.98, 0.99, WATER],
    );
    let [lx, lz] = lakes::cell(eye[0], eye[1]);
    for z in lz - 1..=lz + 1 {
        for x in lx - 1..=lx + 1 {
            if let Some(lake) = generator.lake([x, z]) {
                append_mesh(
                    &mut triangles,
                    &lake.mesh(),
                    |[x, _, z]| {
                        [
                            x + (lake.center[0] - origin[0]) as f32,
                            lake.level as f32,
                            z + (lake.center[1] - origin[1]) as f32,
                        ]
                    },
                    Some([0.94, 0.98, 0.99]),
                    WATER,
                );
            }
        }
    }
    if settings.preset == Preset::RiverValley {
        append_mesh(
            &mut triangles,
            &worldcraft_core::river::animated_water_mesh(settings),
            |[x, y, z]| [x - origin[0] as f32, y, z - origin[1] as f32],
            Some([0.94, 0.98, 0.99]),
            WATER,
        );
    }
    let mut nodes = Vec::new();
    build_nodes(&mut triangles, 0, &mut nodes);
    let mut vertices = Vec::with_capacity(if hardware { triangles.len() * 36 } else { 0 });
    let mut packed = Vec::with_capacity(triangles.len() * 96);
    for tri in triangles {
        for (p, normal) in tri.positions.into_iter().zip(tri.normals) {
            push(&mut packed, &[p[0], p[1], p[2], normal]);
            if hardware {
                push(&mut vertices, &p);
            }
        }
        push(&mut packed, &tri.material);
        push(
            &mut packed,
            &[tri.uvs[0][0], tri.uvs[0][1], tri.uvs[1][0], tri.uvs[1][1]],
        );
        push(&mut packed, &[tri.uvs[2][0], tri.uvs[2][1], 0.0, 0.0]);
    }
    TraceScene {
        origin,
        triangles: packed,
        nodes: nodes
            .iter()
            .flatten()
            .flat_map(|v| v.to_le_bytes())
            .collect(),
        vertices,
    }
}

fn push(buffer: &mut Vec<u8>, data: &[f32]) {
    buffer.extend(data.iter().flat_map(|v| v.to_le_bytes()));
}

fn build_nodes(triangles: &mut [Triangle], start: usize, nodes: &mut Vec<[f32; 8]>) -> usize {
    let index = nodes.len();
    let mut low = [f32::INFINITY; 3];
    let mut high = [f32::NEG_INFINITY; 3];
    let mut center_min = low;
    let mut center_max = high;
    for tri in triangles.iter() {
        for axis in 0..3 {
            let p = tri.positions.map(|v| v[axis]);
            low[axis] = low[axis].min(p[0].min(p[1]).min(p[2]));
            high[axis] = high[axis].max(p[0].max(p[1]).max(p[2]));
            let center = p.iter().sum::<f32>() / 3.0;
            center_min[axis] = center_min[axis].min(center);
            center_max[axis] = center_max[axis].max(center);
        }
    }
    nodes.push([
        low[0],
        low[1],
        low[2],
        start as f32,
        high[0],
        high[1],
        high[2],
        triangles.len() as f32,
    ]);
    if triangles.len() > 6 {
        let span = |axis: usize| center_max[axis] - center_min[axis];
        let axis = (0..3).max_by(|&a, &b| span(a).total_cmp(&span(b))).unwrap();
        let median = triangles.len() / 2;
        let center = |tri: &Triangle| tri.positions.iter().map(|v| v[axis]).sum::<f32>();
        triangles.select_nth_unstable_by(median, |a, b| center(a).total_cmp(&center(b)));
        let (left, right) = triangles.split_at_mut(median);
        build_nodes(left, start, nodes);
        nodes[index][3] = build_nodes(right, start + median, nodes) as f32;
        nodes[index][7] = 0.0;
    }
    index
}
