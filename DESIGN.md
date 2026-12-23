# Machine Library design

Workshop, not software: cool steel surfaces, warm brass for action, dark lettering. This replaces the Pastel Blocks palette and fonts for this project, because the PRD sets an industrial direction. Its habits stay: main action always visible, few taps, Phosphor icons, motion only as feedback.

**References.** Folders, address path and stable order come from Windows File Explorer (the paper showing in a non-empty folder too). Image-led cards come from Pinterest, on a regular grid so a machine stays where he left it. The Add button and sheet, and "Move here" picker, follow Google Drive.

| Role | Light | Dark |
| --- | --- | --- |
| Background (steel) | `#E3E8EB` | `#192026` |
| Card (plate) | `#F7F9FA` | `#232C33` |
| Text | `#1C252B` | `#E6EBEE` |
| Secondary text | `#475560` | `#B3C0C9` |
| Main action (brass, dark text) | `#D2A03A` | `#D2A03A` |

- **Type:** Barlow Semi Condensed for titles, Barlow for everything else. Card titles 17sp, nothing below 13sp.
- **Folders** always keep the folder outline. A cover sits inside it, so a folder never looks like a loose photo. PDFs show as a page on a desk, photos fill the frame, videos have a play mark. Each also has an icon and word below.
- **Gears** are the one flourish: beside the title they turn as the shelf scrolls, and once when a share is saved. The teeth really mesh (12 and 8 teeth, same module). An engineer will check.
- One brass button per screen. Touch targets at least 48dp. Nothing depends on a long press or on color alone.
- One column when text is large. No gradients, no text over photos.
- **First run** is practice, not slides: one instruction per screen, and he taps the real control to go on (the Duolingo pattern, without a mascot, because this is a work tool for an adult). It can be skipped, and replayed from "How to use" in the menu.
