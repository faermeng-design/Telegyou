# Telegyou Material paths

SVG path data in local design units, exported from the supplied Figma community libraries. No remote font or runtime Figma access is needed.

* `m3-icons.json` uses a 24 × 24 viewBox. Search, mic, send, settings and archive come from the vector children of search, sensors/mic, sharing/send, system/settings and mockups / archive in *Material 3 & Android 15 (Community)*. The other paths are outlined Material Symbols from *Google Material 3 Expressive — Design System (Unofficial) (Community)*, scaled by 24 with the glyph Y axis inverted.
* `m3-shapes.json` uses a 96 × 96 viewBox. Each key names the corresponding Shape component in the Expressive file. The paths include the vector layer translation.

The build embeds these paths into local inline SVG and Android PathParser constants. Preserve even-odd fill for cutouts. Google Material Symbols are distributed under the Apache License 2.0. Review community resource terms before redistribution.

The generator in `mod/material_shapes.py` samples each closed cubic path at 48 angles for loading and password visuals. It validates the shape range before emitting Android float constants. Authentication and password input logic do not use the contour values.
