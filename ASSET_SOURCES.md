# Asset sources and licensing audit

The dataset records the original file path, source project and SHA-256 for each input in [glyphs.json](data/glyphs.json). [components.json](data/components.json) records the source of each package/activity pair. [render-report.json](data/render-report.json) records excluded and duplicate renderings. Counts are computed from the distributed images after deduplication.

| Selected upstream | Pinned commit | Scope and permission |
| --- | --- | --- |
| [Lawnicons](https://github.com/LawnchairLauncher/lawnicons/tree/eca359be1f5e11c3293fff4bff7529493e5a50f7) | eca359be1f5e11c3293fff4bff7529493e5a50f7 | Apache-2.0. Imports selected SVG files, appfilter entries and the Gradle wrapper. The importer skips upstream quality flags by default and retains individually selected priorities. |
| [Frost](https://github.com/dkanada/frost/tree/bbfbe76f224feea565cb5b0f26a91e992ad8c77e) | bbfbe76f224feea565cb5b0f26a91e992ad8c77e | GPL-3.0. Includes editable SVGs, original license and full source for the derived pack. |
| [Phosphor](https://github.com/phosphor-icons/core/tree/2b75f3ad12b420c9504ef05df8d2564a28f8500e) | 2b75f3ad12b420c9504ef05df8d2564a28f8500e | MIT. Selected filled forms and preserved license. The selection table is art/selection.json. |
| [Valenced](https://github.com/Valenced/valenced/tree/f028f8180abd486b17367a63fe1e2e2906d2c00f) | f028f8180abd486b17367a63fe1e2e2906d2c00f | GPL-3.0 logo in assets/logo.svg, with original and adapted copies. The separate AGPL patch code is used as component evidence only. |
| [AZenith](https://github.com/Liliya2727/AZenith/tree/f0a1fcf919c0f855b4266647e7041b954ac4b3f7) | f0a1fcf919c0f855b4266647e7041b954ac4b3f7 | Apache-2.0. The supplied monochrome vector and actual launcher alias are derived from manager/app. Original license and NOTICE.md are included. |
| [scikit-image](https://github.com/scikit-image/scikit-image/tree/a160f384523ac70173d069954b7084bee79fb68e) | a160f384523ac70173d069954b7084bee79fb68e | SpaceX photograph, skimage/data/rocket.jpg. Public-domain status is documented in the [dataset reference](https://scikit-image.org/docs/stable/api/skimage.data.html#skimage.data.rocket). |

## Additional collections reviewed

| Collection | Decision |
| --- | --- |
| [Droplet](https://github.com/teamallgit/Droplet) | No explicit license for redistributing its finished pack was found in the repository reviewed. Omitted. |
| [Arcticons](https://github.com/Arcticons-Team/Arcticons) | Code is GPL-3.0 and artwork is separately CC BY-SA 4.0. Reviewed as a source of mappings and line icons. Selected sets already provided broad coverage with heavier marks. |
| [iOSIconPack](https://github.com/SysAdminDoc/iOSIconPack) | MIT project offering multiple visual eras and colored artwork. The colored tiles do not match the transparent single-style specification. |
| [glass-icons](https://github.com/roquerodrigo/glass-icons) | MIT PWA composition tool with separately sourced icon collections. No matching mapped Android pack was imported. |
| [Simple Icons](https://github.com/simple-icons/simple-icons) | Project-level CC0 and separate brand licensing/trademark guidance require per-brand review. Selected Android sources and Phosphor covered the intended marks. |
| [Tabler](https://github.com/tabler/tabler-icons) | MIT, with solid and outline icons. Phosphor already supplied a coherent filled utility set. |
| [Lucide](https://github.com/lucide-icons/lucide) | ISC with MIT notices for Feather-derived artwork. The primarily outlined utility collection overlaps the selected sources. |
| [GlassLauncher](https://github.com/Shivam5560/GlassLauncher) | The project implements launcher-side glass rendering. Its runtime and artwork were omitted. |
| iGlassOS | Commercial visual reference only. The supplied reference images, its artwork and any paid APK are excluded from the repository. |

## Adaptations and trademarks

The release combines permissively licensed inputs with GPL-3.0 artwork and supplies the corresponding source. Apache documents compatibility with GPL version 3. Individual upstream copyright notices and original files are preserved. Marks remain the property of their respective owners. [Apache compatibility statement](https://www.apache.org/licenses/GPL-compatibility.html)

The source-specific descriptions in art/additions.json identify the evidence for manually reviewed entries. For OneGlass, inspection of version 8.93-DualWallpaper-r3 found a module settings activity and no advertised launcher activity. OneGlass / Blur Icons, RCKeyboard and Dynamic Island have manual picker artwork. An unverified package/activity pair contributes zero to automatic coverage. Submitted requests stay on the user's device until they choose to share them.

## Version 1.1.0 feedback

New original glyphs under art/curated/original/custom_*.svg are licensed GPL-3.0-only. No proprietary APK artwork is extracted. Entries in art/additions.json record evidence. iSettings, LiquidClock and Papillon launcher components were inspected in source manifests and configuration. Apps without verified activities are manual picker entries only. Previously verified ChatGPT and Valenced components retain explicit artwork overrides.

## Version 1.2.0 mappings

The exact app components in art/verified_components.json were observed using Android's launchable-activity query in a compatibility report. Only app identifiers and icon slugs are retained, not an uploaded device inventory. Five additional original symbols are GPL-3.0-only. Existing source licensing and provenance are unchanged.

## Version 1.3.0 original refinements

22 existing project-original SVGs were revised as geometric interpretations, not proprietary logo extractions. Existing GPL-3.0-only licensing, upstream pins and component evidence remain unchanged. No new upstream glyphs were imported.

## Version 1.3.1

Claude uses an original GPL-3.0-only radial glyph. The icon-request export provided the package and activity; its proprietary preview bitmap is not redistributed.

## Version 2.0.1

Four project-original glyphs (Samsung Phone, Samsung Gallery, KernelSU and DirtyFrag) use GPL-3.0-only. Dedicated mappings reuse existing launcher keys from the pinned catalog; no extracted proprietary assets were distributed. Other mappings and upstream artwork are unchanged.
