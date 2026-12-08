# Third-party notices

- WorldCraft companion code is available under the repository's MIT license.
- [ReTerraForged: From the Ashes 0.0.35](https://github.com/Vladeezyy/reterraforged/tree/v0.0.35-1.21.11) is a separate LGPL-3.0-only dependency. Credits go to dags, racoonman2 and Vladeezyy. The Alpine datapack is derived from its published preset, with changes reproducible through `scripts/prepare.py`. The derived datapack is distributed under LGPL-3.0-only with the license texts in the ZIP. Upstream MIT notices are included.
- [Terrain Diffusion Minecraft 2.2.0](https://github.com/xandergos/terrain-diffusion-mc/releases/tag/v2.2.0) by Alexander Goslin is a separate MIT-licensed dependency and provides the bridge's models and ONNX Runtime. For legacy worlds, the retained `EDMScheduler.java` derives from Terrain Diffusion and preserves the Apache 2.0 notice from the TSAIL and Hugging Face teams.
- The [Terrain Diffusion ONNX checkpoints](https://huggingface.co/xandergos/terrain-diffusion-30m-onnx/tree/ad2df557eca5645f588766101cf3bc3682455c3e) are MIT licensed. The original mod validates the bridge's model files. WorldCraft independently validates the legacy coarse model.
- [MixinSquared 0.3.9](https://github.com/Bawnorton/MixinSquared) is bundled as an unmodified MIT-licensed nested JAR. Its notice is in `licenses/MixinSquared-MIT.txt`.
