# Packaging & distribution

SmartDSA ships as a self-contained Windows application: the installer bundles a trimmed Java
runtime, so the doctor needs **no Java installed** — they double-click and run.

## What gets built

| Artifact | How | For |
|----------|-----|-----|
| `SmartDSA-<ver>.msi` | `jpackage --type msi` | Normal install (Start-menu + desktop shortcut, uninstaller) |
| `SmartDSA-<ver>-portable.zip` | zipped `jpackage` app-image | No-install use (unzip, run `SmartDSA.exe`); good for locked-down hospital PCs |

Both embed the obfuscated application jar and a jlink runtime (~150 MB unpacked).

## Build locally

Requires JDK 21+ and Maven 3.9+ on `PATH`.

```powershell
pwsh -File package\build-windows.ps1 -Version 0.1.0
```

The script: builds the obfuscated jar, runs a headless self-test (and aborts if it fails),
produces the portable zip, and — if the WiX Toolset is installed — the `.msi`. Output lands in
`build\`.

To build the `.msi` locally install the **WiX Toolset 3.14** and put it on `PATH`. Without WiX you
still get the portable zip, and GitHub Actions builds the `.msi` for you.

## Build via CI (recommended)

`/.github/workflows/release.yml` builds both artifacts on GitHub's Windows runners (WiX is
preinstalled) and attaches them to a GitHub Release.

```powershell
git tag v0.1.0
git push origin v0.1.0
```

Watch the run under the repo's **Actions** tab; the installer and portable zip appear on the
**Releases** page when it finishes.

## Code protection

The proprietary algorithms (`org.smartdsa.**`: classification, mask selection, motion estimation,
subtraction) are obfuscated with ProGuard during the `-Pobfuscate` build — classes and methods are
renamed (e.g. `MaskSelector` → `a.c.c`) and source/line debug info is stripped. Third-party
libraries are left untouched so runtime behaviour is unchanged.

> **Honest limitation.** Java bytecode can always be decompiled; obfuscation makes the result
> unreadable and unmaintainable, not impossible to recover. It raises the bar — it is not DRM.
> The `proguard_map.txt` produced by each build is the de-obfuscation key and is **git-ignored**;
> keep a copy of the map for any release you need to debug from a stack trace.

## Still to do (future releases)

- **Code-signing** the `.exe`/`.msi` with an Authenticode certificate, to remove the Windows
  SmartScreen warning. Wire the signing step into `release.yml` once a certificate is available.
- macOS (`.dmg`, notarized) and Linux (`.rpm`/AppImage for the Fedora clinicians) targets.
- A custom license-key / activation check for paid tiers.
