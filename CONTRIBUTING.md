# Contributing

1. Confirm the application label, package and launchable activity using the in-app local request or an upstream manifest. Include public evidence or a self-collected component string. Review the request locally before sharing it.
2. Check data/glyphs.json for existing artwork. Prefer a recognizable solid mark. For curated additions, include the original source, exact revision, license, attribution and rights to modify and redistribute it. Put original work in art/curated/original.
3. Add source data to art/additions.json with its path, label, evidence, license and components. An empty component list creates a selectable manual icon. A precomposed PNG or SVG can use kind set to glass after it passes the same style, size, transparency and licensing review.
4. Regenerate the indexes with tools/import_sources.py, render a sample, run tools/generate.py, then run tools/validate.py. Inspect small icons against all five preview backgrounds. Commit source and generated outputs together.
5. Run the Gradle unit tests, Lint and a release build as listed in README.md.

Original contributions use GPL-3.0-only. Identify third-party notices separately. Never submit store APKs, proprietary icon extracts, reference screenshots from commercial packs, private signing material or request archives containing personal information.
