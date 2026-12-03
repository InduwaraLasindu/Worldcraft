# Worldcraft website

Public project website for the desktop Worldcraft alpha, built with Rust generation and Godot Forward+ rendering. GitHub Pages serves https://induwaralasindu.github.io/Worldcraft/.

## Publication

The Worldcraft website workflow packages and verifies static files on standard hosted Ubuntu runners. Pull requests verify without publishing; pushes to main publish only after checks pass. Pages must use GitHub Actions as its source. No native engine build or development installation on the owner's computer is required.

## Content and images

The website reflects the published [v0.2.0-alpha.18](https://github.com/InduwaraLasindu/Worldcraft/releases/tag/v0.2.0-alpha.18) prerelease (29 November 2026). The release notes and tagged docs/GODOT_RELEASE.md are authoritative for the current client, rather than older Bevy documentation on main. The six PNGs are genuine exported-game captures downloaded at build time from the pinned release and verified against their SHA-256 digests. They are served locally by Pages; the original 4K image is linked on demand. No analytics, remote fonts or client-side API calls are required.

Update the release tag, asset URLs, pinned screenshot hashes, file sizes, feature copy and regression assertions together when a new release is published. Drafts and development artifacts are not public downloads. Distinguish stationary path tracing from real-time exploration and software verification from physical GPU performance.

## QA

- tools/package-site.mjs packages static files and checksum-verifies release screenshots.
- tools/check-site.mjs checks anchors, project-relative links, PNGs and metadata.
- tools/site-browser-check.mjs checks desktop/mobile gallery, keyboard and menu controls, downloads, images, JS-free fallback, 404 recovery, overflow from 320–1440 px and automated accessibility. Browser screenshots and reports are preserved by CI.
