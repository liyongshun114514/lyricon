# Basic Settings

Basic Settings control the lyric container position, size, visibility, and filtering behavior in the
status bar. They affect all app styles and should be adjusted first when position issues occur.

## Entry

Open Lyricon and enter **Basic Settings**.

## Position And Size

| Option          | Description                                      | Recommendation                                        |
|:----------------|:-------------------------------------------------|:------------------------------------------------------|
| Anchor          | Selects the reference view in the status bar     | Adjust first when lyrics are misplaced                |
| Insertion order | Inserts lyrics before or after the anchor        | Use together with the anchor                          |
| Width           | Limits the maximum lyric view width              | Avoid covering clock, signal, battery, or other icons |
| Margins         | Sets outer spacing around the lyric view         | Use for overall position tuning                       |
| Paddings        | Sets spacing between content and container edges | Use for visual spacing                                |

Margin and padding values are ordered as left, top, right, bottom, in pixels.

## ColorOS Fluid Cloud

While Fluid Cloud is visible, Lyricon adjusts the lyric container width to follow the visible pill,
including changes while it grows or shrinks. Use **Gap between lyrics and Fluid Cloud** to set the
spacing in dp (default: 8 dp). Changes apply while dragging, without restarting System UI or playback.

When the pill disappears, the normal portrait or landscape width applies again. If space runs out,
try a smaller gap, hide the lyric logo, or choose another anchor.

## View Rules

**Configure view visibility rules** controls how certain status bar views behave while lyrics are
playing. A common use case is hiding system views that overlap with lyrics.

System UI view hierarchies vary by ROM, so rules may need to be reconfigured after a system update.

## Blocked Lyric Regex

**Blocked lyric regex** hides lyric lines that match the regular expression. Leave it empty to
disable filtering.

It is useful for blocking:

- Ads or source markers.
- Placeholder text.
- Fixed lyric fragments you do not want to display.

## Chinese Conversion

| Option                 | Description                                   |
|:-----------------------|:----------------------------------------------|
| Keep original          | Do not convert lyric text                     |
| Convert to Simplified  | Convert Chinese lyrics to Simplified Chinese  |
| Convert to Traditional | Convert Chinese lyrics to Traditional Chinese |

## Visibility And Hide Policies

| Option                     | Description                                                          |
|:---------------------------|:---------------------------------------------------------------------|
| Hide on lock screen        | Hides lyrics on the lock screen                                      |
| No lyric hide timeout      | Hides the lyric view after a delay when no lyrics are available      |
| No update hide timeout     | Hides the lyric view after lyric updates stop                        |
| Keyword match hide timeout | Hides the lyric view after a keyword rule is matched                 |
| Keyword regex list         | One regex per line; matching lyrics trigger the keyword hide timeout |

A timeout value of `0` means never hide.

## Tuning Recommendations

1. Choose the anchor and insertion order first.
2. Adjust width to avoid status icons.
3. Use margins and paddings for fine tuning.
4. Configure view rules and hide policies only when specific scenes still overlap.
