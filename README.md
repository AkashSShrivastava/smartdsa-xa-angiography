# SmartDSA

[![build](https://github.com/AkashSShrivastava/smartdsa-xa-angiography/actions/workflows/build.yml/badge.svg)](https://github.com/AkashSShrivastava/smartdsa-xa-angiography/actions/workflows/build.yml)
![Java 21](https://img.shields.io/badge/Java-21-orange)
![DICOM XA](https://img.shields.io/badge/DICOM-XA-blue)

Digital Subtraction Angiography (DSA) viewer for X-ray angiography (XA) DICOM runs.

It opens an exported angio study, **recognises which runs need subtraction** (DSA) and which must stay unsubtracted (fluoroscopy: wire / catheter / device movement), **finds the mask frame automatically**, **corrects patient motion** and shows the subtracted cine.

> M.Tech dissertation project (BITS Pilani WILP, Semester 4), built with interventional neuro-radiology clinicians. Research prototype – not for primary diagnosis.

## Input → Output

| Input | Output |
|-------|--------|
| A folder (CD / USB / PACS export) or a single `.dcm` file containing XA multi-frame runs (uncompressed, 8- or 16-bit) | On screen: run list sorted into **DSA / FLUORO / SINGLE**, subtracted cine for DSA runs, original cine for fluoro runs |
| | Export: current frame as **PNG**, whole run as **animated GIF** (for slides) or **PNG sequence** |

## Features (v0.1)
- Run classification from DICOM metadata (description, frame rate, image type, pixel intensity relationship)
- Mask: **first frame** by default (clinical practice), or **Smart** = last frame before contrast, detected from the contrast-inflow curve (robust to catheter / patient motion). Default selectable in Settings.
- **Automatic motion correction**: global pixel shift + local block-wise displacement field (handles breathing / swallowing), computed in the background; manual fine shift on top
- Log-domain subtraction, mask averaging, landmarking, invert
- Cine playback, zoom/pan, window/level, contrast/brightness by right-drag
- "Hide patient identity" switch (on by default) for teaching and screenshots

## Install (Windows)
No Java needed — the installer bundles its own runtime.

1. Download `SmartDSA-<version>.msi` (installer) or `SmartDSA-<version>-portable.zip` (no-install) from the repo's **[Releases](https://github.com/AkashSShrivastava/smartdsa-xa-angiography/releases)** page.
2. Run the `.msi` and follow the prompts, **or** unzip the portable build and run `SmartDSA.exe`.

> The build is not yet code-signed, so Windows SmartScreen may show "Windows protected your PC". Click **More info ▸ Run anyway**. Code-signing is on the roadmap.

See [docs/packaging.md](docs/packaging.md) to build the installer yourself.

## Build & run (from source)
Requires **JDK 21+** and Maven 3.9+.

```bash
mvn clean package
java -jar smartdsa-app/target/smartdsa.jar            # or run-smartdsa.bat / run-smartdsa.sh
java -jar smartdsa-app/target/smartdsa.jar <folder>   # open a study directly
```

**IntelliJ IDEA:** File ▸ Open ▸ select this folder's `pom.xml` ▸ *Open as Project*. Set Project SDK to 21. Run `org.smartdsa.app.SmartDsaApp`.

A prebuilt `smartdsa.jar` is attached to every CI run (Actions ▸ build ▸ Artifacts).

## How it works
1. **Scan** – every DICOM file in the folder is read header-only with dcm4che; the pixel data is located, not decoded, so large studies open quickly.
2. **Classify** – each run is labelled DSA / FLUORO / SINGLE: frame count → Mask Subtraction Sequence → series description → acquisition signature (frame rate, ORIGINAL/DERIVED, LOG/LIN, run length).
3. **Mask** – first frame (default) or *Smart*: the last frame before the contrast-inflow burst, found from a motion-robust, one-sided darkening curve.
4. **Motion correction** – coarse-to-fine global shift, then a local block-wise displacement field (median-filtered) used to warp the mask before subtraction.
5. **Subtract** – log-domain `live − mask` with gain, background, landmark and invert. Fluoroscopy runs are shown unsubtracted.

## Project layout
```
smartdsa/
├── smartdsa-core/        DICOM I/O, classifier, mask selector, motion estimator, renderer, export (no UI)
│   └── src/test/         unit tests on synthetic runs
├── smartdsa-app/         Swing desktop application (FlatLaf)
├── docs/                 proposal, 30-day plan, baseline plugin review
└── run-smartdsa.bat/.sh  launchers for the built jar
```

| Module | Purpose |
|--------|---------|
| `smartdsa-core` | DICOM reading (dcm4che), run classifier, mask selector, motion estimator, subtraction renderer, export. No UI. |
| `smartdsa-app` | Desktop application (Swing + FlatLaf) |
| `smartdsa-weasis-plugin` *(planned)* | Same features inside the Weasis viewer |

## Tests
```bash
mvn test
```
Covers classification (by description and by acquisition signature), mask detection, recovery of a known motion shift and subtraction output, all on synthetic runs.

## Shortcuts
Space play/pause · ←/→ frame · PgUp/PgDn run · **S** subtraction · **F** first-frame mask · **A** smart mask · **T** motion correction · **M** current frame as mask · **C** auto contrast · **I** invert · Alt+arrows shift mask · mouse wheel = frames · Ctrl+wheel = zoom · right-drag = contrast/brightness · F1 all shortcuts.

## Status & roadmap
- [x] Desktop viewer with run classification, automatic mask, motion correction, PNG/GIF export
- [ ] DICOM export of the subtracted run (derived XA / Secondary Capture)
- [ ] Weasis plugin (`smartdsa-weasis-plugin`)
- [ ] Compressed transfer syntaxes (JPEG / JPEG-LS)
- [ ] Evaluation against clinician labels and vendor-subtracted reference videos

## Data
This repository contains **no patient data**. `.gitignore` blocks DICOM, MP4 and data folders; case references in the docs are de-identified (CASE01, CASE02).

## Disclaimer
Research prototype developed for an academic dissertation. It is **not** a certified medical device and must not be used for primary diagnosis or treatment decisions.

## Author
Akash Shekhar Shrivastava – M.Tech, BITS Pilani WILP
