# Separately licensed materials

The [Precision Cam Proprietary License](LICENSE) applies within the scope stated in that file. The materials below keep their stated licenses and notices. Where a component ships with a license file, package notice, or attribution, consult that text for the applicable terms.

| Material | Terms and provenance |
| --- | --- |
| Android app font, JetBrains Mono | [SIL Open Font License 1.1](app/src/main/assets/licenses/JetBrainsMono-OFL.txt) |
| Website font, National Park | [SIL Open Font License 1.1](site/assets/fonts/OFL.txt) |
| Website photos derived from the HDR+ Burst Photography Dataset | Hasinoff et al. The project processes these images and credits the dataset in the [website documentation](site/README.md). [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/) |
| Two pictures of the app's introduction | Derived from the HDR+ Burst Photography Dataset, [CC BY-SA 4.0 notice](app/src/main/assets/licenses/welcome-photos-CC-BY-SA.txt) |
| Reader of codes, ZXing core | [Apache-2.0 notice](app/src/main/assets/licenses/zxing-APACHE-2.0.txt) |
| Portrait outline weights | MediaPipe Selfie Segmentation [Apache-2.0 notice](core/contracts/src/main/resources/person-outline.LICENSE.txt) |
| Gallery face detection, scene classification, and face recognition weights | [Gallery model notices](core/contracts/src/main/resources/gallery-networks.LICENSE.txt) cover the Apache-2.0 MediaPipe and TensorFlow materials and the dlib public-domain model as packed by @vladmandic/face-api under MIT |
| Optional DnCNN experimental model | [MIT notice](lab/denoise/src/main/assets/denoise/LICENSE-DNCNN.txt) and [model provenance](experiments/denoise/MODEL_REVIEW.md) |
| Designated synthetic neural-lab controls | [CC0 1.0 for the designated source materials](experiments/neural/LICENSE-CONTROLS.txt) and [packaged controls](lab/neural/src/main/assets/controls/LICENSE-CONTROLS.txt) |

Dependency coordinates in the [Gradle version catalog](gradle/libs.versions.toml), and any separately distributed or resolved dependencies, remain subject to their own terms. This inventory identifies known materials and points to their notices. For any release or dependency change, check the actual source and packaged contents, including transitive dependencies. Preserve the required copyright and license notices, attribute any modifications where required, and review redistribution rights before shipping. If provenance or permission is unclear, resolve it before including the material in a release.
