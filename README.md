# LiquidIcons

A free, standalone Android icon pack with one **Liquid Clear** finish. The white glyphs sit on a thin translucent squircle. The launcher composites each PNG directly over your wallpaper. The dashboard works offline and requests no permissions.

![32 Liquid Clear icons rendered from the Android resources](docs/previews/color.png)

Current counts are computed in [counts.json](app/src/main/assets/counts.json).

Applications can share artwork or expose several launcher activities. Manual picker entries count as artwork only. Figures come from the [generated catalog](app/src/main/assets/counts.json). [See the same 32 icons on five backgrounds](docs/previews).

## Install and apply

Install the universal APK from [GitHub Releases](https://github.com/Vadinyt/LiquidIcons/releases). For updates, add this repository URL to Obtainium and select its GitHub source. Android 8.0 and later are supported. The project compiles against API 37.0 and targets Android 17.

**Samsung One UI Home:** Open Good Lock → Theme Park → Icon → Create new → Iconpack → LiquidIcons. Keep the shape and color controls at their defaults, save the theme and tap Apply. To revert, apply the default icon theme. Theme Park may need to rebuild a saved theme after installing apps or updating the pack.

**Nova, Lawnchair, Smart Launcher, Niagara and Hyperion:** Choose LiquidIcons in the launcher's icon-pack settings. The manifest advertises common icon-pack discovery actions. The pack provides component mappings, a manual picker index and the icon name array. Launcher versions differ in how they present individual icons. [Samsung Community guide](https://community.samsung.com/t5/application-et-services-mobiles/tuto-good-lock-theme-park/td-p/11147887) · [Niagara developer guide](https://help.niagaralauncher.app/article/24-resources-for-icon-developers)

## Dashboard

- Browse or search the icon library by name and category. Tap an icon to preview and export the same PNG artwork.
- Open **Apps** to check the exact launcher activities visible to the current Android profile. Missing activities can be exported individually as a local ZIP containing the name, package, activity and original icon preview.
- On Android 13 and later, apps that supply a monochrome adaptive icon can produce a personal Liquid Clear preview. Save the PNG and apply it through a compatible launcher's per-icon editor or Theme Park's **Change icons**. Some providers require saving the image to Pictures for Gallery to display it.
- Export a local JSON component list from Apps for accurate mapping reports; review it before sharing.
- Read the installation guide, source link and open-source licenses offline. Nothing runs in the background after application.

## Liquid Clear Studio (2.0)

The **Studio** tab edits an individual icon without modifying the bundled pack. Select a catalog icon, a transparent PNG, a local SVG, or an available Android 13+ monochrome layer. Compare the original with the edited PNG; adjust surface, rim, depth, glyph scale and shadow. Export at 144, 256 or 512 px, or save an image variant locally. SVG imports accept a bounded subset of geometric elements; CSS, external resources, scripts, masks, filters and embedded images are rejected. Bundled icon edits recover a mark from the distributed 144 px bitmap, not the original vector. Imported SVGs and the glass surface render at high resolution, but a recovered raster glyph cannot gain new source detail.

Use an explicitly selected wallpaper file for the preview; optional preview blur is local to the app (Android 12+). The four-column preview is a simulation, not a readout of the actual launcher layout. The sampled alpha diagnostic describes the source PNG, not Theme Park's private compositing. Exported images are static and must be applied individually using supported launcher tools.

Save named presets and favorites, export or restore their JSON settings, and save local alternative PNGs. Settings backups do not include imported wallpapers or image variants; export variants separately. Catalog selection and missing requests can be exported as ZIPs. Batch generation reports which apps supply a usable native monochrome layer and which do not. New apps are rescanned in the foreground when opening or returning to Home/Apps.

Update and source-download links open the user's browser (no network permission). Obtainium remains the supported automatic update workflow. Verify the license of any imported artwork before sharing it. Icon history is based on actual tagged picker catalogs, including deduplication changes.

## Build and reproduce

Use JDK 17, Android SDK Platform 37.0, Build Tools 36.0.0, and the checked-in Gradle wrapper. Normal app builds use committed artwork.

```sh
./gradlew :app:testDebugUnitTest :app:lintRelease :app:assembleRelease
```

To regenerate artwork, use Python 3.12 and the pinned rendering dependencies. These commands start at the repository root.

```sh
python3 -m venv .venv
. .venv/bin/activate
pip install -r tools/requirements.txt
python tools/generate.py --sample
python tools/generate.py
python tools/validate.py
```

Edit the 512 × 512 SVG surface in art/liquid-clear.svg. Source vectors live in art/glyphs and art/curated. Run `python tools/generate.py --master instagram` to export a self-contained editable SVG and its 512 px PNG side by side in .cache/masters. Android ships a single 144 px transparent resource per unique icon. Use `python tools/import_sources.py` to rebuild the input dataset from the exact upstream commits. The manual asset workflow also restores the licensed test photograph and Gradle wrapper.

## Validation and limitations

The validator checks every glyph hash, resource reference, PNG size, corner alpha, glyph opacity, duplicate pixel image, picker entry and reported count. Preview sheets use production PNGs on dark, bright, colorful, blurred and detailed photographic backgrounds. Release CI runs asset validation, unit tests and Android Lint without starting emulators. Device smoke-test scripts remain available for manual validation; future releases do not automatically certify runtime behavior. Release signing uses a persistent repository secret and a pinned public certificate fingerprint. Release assets include the APK and its SHA-256.

The effect is static. Bright, low-contrast wallpapers can make white glyphs harder to see. Some niche apps retain recognizable outlined upstream marks. Clock and calendar artwork is static. Component mappings come from pinned upstream catalogs or inspected manifests, and may vary by app release, region or profile. A missing activity can be requested from the app. Version 1.0.0 was installed and applied on a physical Galaxy S23+ running One UI 9 using Theme Park, as reported with screenshots. Mapped icons retained visible transparency; niche apps remained unmapped or used incorrect glyphs. Version 1.1.0 requires renewed physical-device validation.

[Asset provenance and audit](ASSET_SOURCES.md) · [Notices](THIRD_PARTY_NOTICES.md) · [Contributing](CONTRIBUTING.md) · [GPL-3.0](LICENSE)

## Automatic releases

Every push to `main` runs the asset-routing workflow. It compares rendering inputs with the latest stable release and regenerates assets only if needed. After successful regeneration (or when no regeneration is needed), the workflow dispatches the build with the exact commit SHA. Pull requests run validation only. Manual dispatch remains available; set `publish: false` to perform validation without a stable release. The build checks that the stable version and versionCode increase, skips already-published complete releases, refuses to overwrite drafts or incomplete releases, and only signs with the persistent key for an eligible main-branch release. The publication job requires successful asset validation, unit tests, Android Lint, compilation, signing and checksum verification; it rechecks the branch and release immediately before publishing. No emulator is required.
