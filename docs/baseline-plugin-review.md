# Review of the doctors' Weasis XA Subtraction plugin (baseline)

Source: `02-reference/doctor-plugin/weasis-xa-subtraction/` (unchanged copy of the mailed zip).
Target: Weasis 4.7.2, Java, built on Fedora 44.

## What it does today
- Adds an "XA Subtraction" dockable tool to the Weasis 2D viewer.
- User picks a mask frame with a slider -> `SubtractionOp` computes `frame - mask + 4096` (or inverted) with OpenCV and shows it.
- `XaSubtractionUtil` can detect a vendor Mask Subtraction Sequence (0028,6100).

The README itself says the classes are a *scaffold* written from documentation, not compiled against 4.7.2.

## Gaps found (checked against our real data)

| # | Issue | Evidence | Impact |
|---|-------|----------|--------|
| 1 | `pom.xml` has `<packaging>pom</packaging>` | pom.xml | `mvn install` builds **no jar** -> nothing to load into Weasis. Must be `bundle`. |
| 2 | Offset hard-coded to 4096, output forced to 16-bit | SubtractionOp | Our data is **8-bit** (BitsStored=8). Result sits around 4096 with the original window/level -> washed-out or blank image. Offset/window must follow bit depth. |
| 3 | Mask frame chosen manually | XaSubtractionTool | Slow for the doctor; no automatic "last pre-contrast frame" detection. |
| 4 | Embedded-mask branch never used | inventory: **0 of 122** series carry (0028,6100) | Philips runs here never encode the mask -> auto mask selection is required, not optional. |
| 5 | No motion correction (pixel shift / registration) | — | Any head/patient movement between mask and contrast frame -> misregistration artefacts (bone edges). |
| 6 | No run classification | 34 fluoro runs + 35 single frames in data | Tool is offered on fluoro sequences that should **not** be subtracted (doctors' own comment). |
| 7 | `INPUT_IMG` set once on button click | applySubtraction() | Needs verification: during cine playback the subtraction may not follow the current frame. |
| 8 | No export | — | Subtracted run cannot be saved as DICOM / MP4 for reports or PACS. |
| 9 | Several Weasis API names unverified (`getDisplayOpManager`, `addImageOperationAction`, ...) | README "honesty note" | Will not compile until fixed against Weasis sources. |
| 10 | Mixed intensity domains | DSA runs: PixelIntensityRelationship=LOG; fluoro DERIVED runs: LIN | Subtraction is only meaningful in log domain; LIN data must be log-transformed first. |

## What we keep
- The overall idea and UX (tool panel in Weasis, non-destructive display op).
- The OpenCV-based op structure.
- The README's build/launch steps (`felix.extended.config.properties`) for testing on Fedora.
