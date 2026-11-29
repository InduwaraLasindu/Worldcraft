//! Conservative four-neighbor thermal transport. All fluxes read the previous
//! iteration, so traversal order does not change the result.
pub fn thermal_relax(heights: &mut [f64], width: usize, spacing: f64, iterations: usize) {
    assert!(width >= 2 && heights.len() == width * width);
    assert!(spacing.is_finite() && spacing > 0.0 && heights.iter().all(|v| v.is_finite()));
    let mut above = vec![[0.0; 4]; width];
    let mut current = above.clone();
    let mut below = above.clone();
    let talus = spacing * 0.60;
    for _ in 0..iterations {
        flux_row(heights, width, 0, talus, &mut current);
        for z in 0..width {
            // Compute the next row's flux while this row still has its old
            // heights. It is then safe to write this row in place.
            if z + 1 < width {
                flux_row(heights, width, z + 1, talus, &mut below);
            }
            for (x, height) in heights[z * width..(z + 1) * width].iter_mut().enumerate() {
                let mut h = *height;
                for outgoing in current[x] {
                    h -= outgoing;
                }
                if x > 0 {
                    h += current[x - 1][0];
                }
                if x + 1 < width {
                    h += current[x + 1][1];
                }
                if z > 0 {
                    h += above[x][2];
                }
                if z + 1 < width {
                    h += below[x][3];
                }
                *height = h;
            }
            std::mem::swap(&mut above, &mut current);
            std::mem::swap(&mut current, &mut below);
        }
    }
}

fn flux_row(heights: &[f64], width: usize, z: usize, talus: f64, row: &mut [[f64; 4]]) {
    let transfer = |from: f64, to: f64| (from - to - talus).max(0.0) * 0.045;
    for (x, flux) in row.iter_mut().enumerate() {
        let i = z * width + x;
        let h = heights[i];
        *flux = [
            if x + 1 < width {
                transfer(h, heights[i + 1])
            } else {
                0.0
            },
            if x > 0 {
                transfer(h, heights[i - 1])
            } else {
                0.0
            },
            if z + 1 < width {
                transfer(h, heights[i + width])
            } else {
                0.0
            },
            if z > 0 {
                transfer(h, heights[i - width])
            } else {
                0.0
            },
        ];
    }
}
#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn sediment_is_conserved_and_peak_relaxes() {
        let mut h = vec![0.0; 21 * 21];
        h[10 * 21 + 10] = 200.0;
        let before = h.iter().sum::<f64>();
        thermal_relax(&mut h, 21, 8.0, 12);
        assert!((h.iter().sum::<f64>() - before).abs() < 1e-9);
        assert!(h[10 * 21 + 10] < 100.0);
        assert!(h[10 * 21 + 11] > 0.0);
        assert!(h.iter().all(|v| v.is_finite() && *v >= 0.0));
    }
    #[test]
    fn stable_talus_plane_is_unchanged() {
        let mut h: Vec<_> = (0..11)
            .flat_map(|z| (0..11).map(move |x| x as f64 * 2.0 + z as f64))
            .collect();
        let original = h.clone();
        thermal_relax(&mut h, 11, 8.0, 8);
        assert_eq!(original, h);
    }
}
