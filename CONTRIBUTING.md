# Contributing to Precision Cam

Bug reports and feature proposals are welcome through [GitHub Issues](https://github.com/chronic-int/precision-cam/issues/new/choose). Check existing issues first. For security or privacy concerns, follow the [security policy](SECURITY.md). Everyone is expected to follow the [code of conduct](CODE_OF_CONDUCT.md).

## Proposing changes

Discuss substantial changes in an issue before implementing them. For source changes, agree on the scope and any permissions needed with the maintainers. The [project license](LICENSE) governs use of the project materials. Submit a focused pull request against `main` and describe the risk, expected behaviour, and verification results. Keep unrelated changes in separate pull requests.

By intentionally submitting a contribution for inclusion, you confirm that you have the authority to submit it and to grant the following permission. For material you own or are authorized to license on those terms, you grant the project rights holders a perpetual, irrevocable, worldwide, royalty-free, non-exclusive license to use, reproduce, modify, and distribute the contribution as part of or in connection with Precision Cam, including commercial releases and sublicensing needed for project distribution. You retain ownership of your contribution. For third-party material, identify its source and license, preserve its notices, and obtain maintainer approval before inclusion. The project's [separately licensed materials](THIRD_PARTY_NOTICES.md) retain their existing terms.

## Verification and privacy

- Follow the build and test instructions in the [README](README.md). For website changes, run `python3 -m unittest discover -s site`.
- For Android changes, state the affected modes and Android versions. Record the build variant, tests run, and whether each result came from an emulator or a physical device. Identify untested paths.
- Use synthetic or properly authorized test data. Remove secrets, account identifiers, device serial numbers, location and EXIF data, and private media from anything you intend to share.
- Explain changes affecting permissions, media retention or deletion, release signing, downloads, and dependencies. For a new dependency, model, photo, font, or fixture, provide its origin, applicable terms, and required attribution.
