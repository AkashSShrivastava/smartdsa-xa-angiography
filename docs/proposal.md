# Dissertation Proposal (draft v0.1 — 30 Nov 2026)

## Working title
**SmartDSA: Automated Run Classification, Mask Selection and Motion-Compensated Digital Subtraction for Neuro-interventional X-ray Angiography, integrated with the Weasis DICOM Viewer**

## 1. Background
In neuro-interventional procedures (e.g. stroke thrombectomy), the C-arm records many X-ray sequences stored as multi-frame DICOM (modality XA). Two kinds matter:

- **Angiography (DSA) runs** – contrast is injected; vessels are only clearly visible after the non-contrast "mask" frame is subtracted, removing bone and soft tissue.
- **Fluoroscopy runs** – show movement of the wire, catheter or device. These must be viewed **unsubtracted**.

The C-arm console shows subtracted images, but once studies are exported (CD/USB/PACS), free viewers such as Weasis show the **raw** frames. Doctors reviewing cases at home, in teaching, or at another hospital lose the subtracted view. The vendor MP4 exports show what is expected, but they are not DICOM, cannot be windowed, measured or re-masked.

## 2. Problem statement
Clinicians using an open-source DICOM viewer (Weasis) cannot reliably view digitally subtracted angiography from exported XA studies because:

1. The exported Philips runs do **not** carry a Mask Subtraction Sequence (0 of 122 series in our data), so the viewer does not know which frame is the mask.
2. A study mixes DSA runs and fluoroscopy runs; subtraction must be applied to the first and **not** to the second.
3. Patient motion between mask and contrast frames causes misregistration artefacts.
4. The existing prototype plugin (from the clinical team) is an uncompiled scaffold with manual mask choice, wrong bit-depth handling, no motion correction and no export.

**Goal:** build a working, clinically usable tool that automatically recognises which runs need subtraction, chooses the mask frame, corrects motion, and displays/exports the subtracted sequence inside Weasis.

## 3. Objectives
1. **Run classifier** – label each series as DSA / fluoro run / single frame, using DICOM metadata first and image-based temporal features as fallback. Target ≥ 95 % agreement with clinician labels.
2. **Automatic mask selection** – detect the last pre-contrast frame from the time–intensity curve. Target: within ±1 frame of clinician choice in ≥ 90 % of DSA runs.
3. **Log-domain subtraction with correct bit-depth handling** and automatic window/level.
4. **Motion compensation** – global pixel-shift (phase correlation) plus optional local/block-based correction; measurably fewer residual artefacts.
5. **Weasis plugin** – live subtraction during cine playback, mask override, on/off toggle, only offered on DSA runs.
6. **Export** – subtracted run as DICOM (derived XA / Secondary Capture, de-identified option) and MP4.
7. **Evaluation** – quantitative (accuracy, SSIM/PSNR vs vendor video, background noise, speed) and qualitative (clinician rating).

## 4. Scope
In scope: single-plane Philips XA multi-frame DICOM (8-bit, 512×512), neuro cases supplied by the clinical team, Weasis 4.7.x, Windows (dev) + Fedora (doctors).
Out of scope: biplane synchronisation, 3D rotational angiography, AI vessel segmentation (stretch goal only), regulatory certification.

## 5. Data (see `03-data/inventory.csv`)
| Case | DSA runs | Fluoro runs | Single frames | Notes |
|------|---------:|------------:|--------------:|-------|
| CASE01 | 23 | 20 | 26 | Stroke thrombectomy; 13 vendor-subtracted MP4s available (reference) |
| CASE02 | 30 | 14 | 9 | Neuro angiography |
| **Total** | **53** | **34** | **35** | 122 series, ~2.1 GB |

Observed signal for classification: DSA runs = "Cerebral 6 fps Normal", ORIGINAL, LOG, 6 fps, 5–37 frames. Fluoro = "Fluoroscopy – stored", often DERIVED, LIN, 15 fps, up to 575 frames.

**Data protection:** files contain patient names and identifiers. Raw data never leaves the local machine, is never committed to GitHub, and all report figures use de-identified images. Written permission from the clinical team / institution to be obtained (see plan, Day 1).

## 6. Methodology / architecture
Java 21+, Maven multi-module, dcm4che (DICOM I/O), OpenCV (image ops — already bundled with Weasis), JUnit 5.

```
smartdsa/
 ├─ smartdsa-core            pure Java, no UI, fully unit-tested
 │   ├─ io        DICOM multi-frame reader, de-identifier, exporters (DICOM, MP4/PNG)
 │   ├─ classify  RunClassifier (metadata rules + temporal image features)
 │   ├─ mask      MaskSelector (time–intensity curve, bolus-arrival detection)
 │   ├─ register  MotionCorrector (phase correlation; block matching)
 │   ├─ subtract  Subtractor (log domain, bit-depth aware offset, auto W/L)
 │   └─ metrics   SSIM, PSNR, background noise, artefact index
 ├─ smartdsa-cli             batch processing + evaluation reports (CSV/HTML)
 └─ smartdsa-weasis-plugin   OSGi bundle: tool panel, live display op, export action
```

Design choice: all algorithms live in `smartdsa-core`, so the dissertation is not blocked by Weasis API issues and every step can be tested from the command line. If Weasis integration slips, a small standalone Swing viewer over the same core is the fallback demo.

## 7. Evaluation plan
| What | Metric | Ground truth |
|------|--------|--------------|
| Run classification | accuracy, confusion matrix | clinician labels for all 122 series |
| Mask selection | frame error, % within ±1 | clinician-chosen mask for 53 DSA runs |
| Subtraction quality | SSIM / PSNR vs vendor MP4 frames; background std-dev | CASE01 vendor videos |
| Motion correction | residual artefact index with vs without correction | same runs |
| Performance | ms per frame, peak memory on the 575-frame run | — |
| Usability | 5-point Likert from 2–3 clinicians | — |

## 8. Expected outcome
A working, open-source Weasis plugin and CLI that the clinical team can use on Fedora, plus the dissertation report, evaluation results and demo video.

## 9. Open questions for the clinical team
1. Are the CASE01 MP4s from the same patient/study as the CASE01 DICOM? Which MP4 matches which series?
2. Can they label each series (DSA / fluoro) and the mask frame they would choose? (A pre-filled sheet from `inventory.csv` will be sent.)
3. Preferred display: dark vessels on light (classic) or inverted?
4. Can more cases be shared (more vendors = better generalisation)?
5. Permission for using de-identified images in the dissertation report.
