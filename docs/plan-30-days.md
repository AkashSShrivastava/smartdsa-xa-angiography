# 30-Day Plan — 1 Dec to 30 Dec 2026

Rule of thumb: build in the morning, write 1 hour every evening. Every week ends with something that runs **and** a report chapter draft.
Adjust the milestone dates once the BITS submission deadlines (outline / mid-sem / final / viva) are confirmed.

## Week 1 — Foundation (Day 1–7, 1–7 Dec)
| Day | Build | Write / admin |
|-----|-------|---------------|
| 1 | Install JDK 21 + check Weasis JDK requirement; create GitHub repo `smartdsa` (private); Maven multi-module skeleton; IntelliJ project | Email doctors: permission, open questions (Proposal §9), labelling sheet |
| 2 | dcm4che reader: load multi-frame XA into frame stack; print header summary | Proposal → finalise abstract & objectives |
| 3 | De-identifier (strip names/IDs) → create `03-data/anonymized`; PNG frame dump | Literature: DSA principles, log subtraction |
| 4 | RunClassifier v1 (metadata rules) + unit tests on inventory | Literature: motion correction in DSA (pixel-shift, registration) |
| 5 | Time–intensity curve extraction; plot for DSA vs fluoro | Literature: DICOM XA, Weasis architecture |
| 6 | RunClassifier v2 (image features fallback when metadata missing) | Chapter 2 (Literature review) draft |
| 7 | **Buffer / review**; tag `v0.1` | **Submit outline / proposal if due** |

## Week 2 — Core algorithms (Day 8–14, 8–14 Dec)
| Day | Build | Write |
|-----|-------|-------|
| 8 | MaskSelector (bolus arrival detection) | Chapter 3 (Problem & requirements) |
| 9 | Subtractor: log domain, bit-depth offset, auto window/level | |
| 10 | MotionCorrector: global phase correlation pixel-shift | Chapter 4 (Design) – architecture diagram |
| 11 | Block-based local shift (optional) + compare | |
| 12 | Exporters: DICOM derived XA + MP4/PNG | |
| 13 | CLI: batch run whole case → outputs + CSV report | Chapter 4 – algorithms |
| 14 | **Buffer**; tag `v0.2`; send sample outputs to doctors | **Mid-sem progress report if due** |

## Week 3 — Weasis integration (Day 15–21, 15–21 Dec)
| Day | Build | Write |
|-----|-------|-------|
| 15 | Clone Weasis at matching tag, build, run plugin archetype "hello" tool | |
| 16 | Port doctors' plugin: fix packaging, API names → loads in Weasis | Chapter 5 (Implementation) |
| 17 | Live per-frame subtraction display op using core | |
| 18 | Auto mask + mask override slider + motion toggle; disable on fluoro runs | |
| 19 | Export action from Weasis; test on 575-frame run (memory/speed) | |
| 20 | Package jar + install guide for Fedora; doctors test | Chapter 5 |
| 21 | **Buffer**; fix doctor feedback; tag `v0.3` | |

## Week 4 — Evaluation and report (Day 22–27, 22–27 Dec)
| Day | Build | Write |
|-----|-------|-------|
| 22 | Evaluation harness: classifier accuracy, mask frame error | Chapter 6 (Evaluation) setup |
| 23 | SSIM/PSNR vs vendor MP4; background noise; motion on/off | |
| 24 | Performance benchmarks; clinician Likert survey | Chapter 6 results, charts |
| 25 | Bug fixes, README, user guide | Chapter 7 (Conclusion, future work) |
| 26 | Record demo video (de-identified data) | Abstract, intro, references |
| 27 | Tag `v1.0` release on GitHub | Full report proof-read |

## Final (Day 28–30, 28–30 Dec)
- 28: Supervisor review fixes.
- 29: Viva slides + demo rehearsal.
- 30: Submit. Spare day for slippage.

## Risks and fallback
| Risk | Fallback |
|------|----------|
| Weasis API / OSGi build fights eat Week 3 | All logic is in `smartdsa-core`; demo via CLI + small Swing viewer; plugin shown as partial |
| Doctors slow to label data | Use metadata labels (already 100 % separable here) + my own mask choice, state as limitation |
| Large runs (150 MB, 575 frames) too slow | Process lazily per frame, downscale preview, cache |
| Vendor MP4s don't map to DICOM series | Use background noise + artefact index + clinician rating instead of SSIM |
