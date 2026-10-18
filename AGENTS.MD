This is a intellij plugin to support z80 assembler. It should target the z80asm assembler.

# z80asm

The command `man z80asm` will give you the manual page for z80asm.

# Platform documentation

The hardware reference manuals (MSX, ZX Spectrum, Amstrad CPC, ColecoVision) are **not** in Kotlin.
They live as markdown with front matter under `src/main/resources/documentation/platforms/`:

- `index.md` lists the platform files in display order.
- `<platform>.md` holds the platform `id`, `name`, `description`, `blurb`, and its category tree.
- `<platform>/<topic>.md` is one documentation topic: `id`, `title`, `summary`, `aliases`, `banner`, then markdown.

`PlatformDocsLoader` reads them off the classpath and `MarkdownRenderer` (flexmark) converts the
body to HTML. Raw HTML passes through, so topics keep `<table>` blocks and the loader supplies the
`<div class='definition'>` banner and `<div class='content'>` wrapper from the `banner` field.

To add a topic: create the `.md` file, then add it under the right `categories:` entry in the
platform file. To add a platform: create the platform `.md` and list it in `index.md`.

