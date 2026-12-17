# LPSMods Common

Shared Minecraft 1.21.1 code for Fabric and NeoForge. Use JDK 21 and the Gradle wrapper.

## Use in another mod

The example uses MrCrayfish’s Framework 0.9.1 for item registration. To resolve it
from GitHub Packages when building tests, set `gpr.user` and `gpr.key` in your
user-level `~/.gradle/gradle.properties` (GitHub username and token with
`read:packages`), or set `FRAMEWORK_MAVEN_USER` and `FRAMEWORK_MAVEN_TOKEN`.
Published Common jars have no Framework dependency.

Run `./gradlew build publish` here to build the library and create a Maven repository
in `build/repo`. Set `local_maven_url` to publish elsewhere. For a persistent
per-user installation, run `./gradlew publishToMavenLocal` and use `mavenLocal()`
in the consuming project instead of the file repository below.

Add the repository to each consuming module. Adjust the path to your checkout.

```groovy
repositories {
    maven {
      name = "Legopitstop (GitHub)"
      url = "https://maven.pkg.github.com/lpsmods/Maven"
      credentials {
        username = findProperty("gpr.user")
        password = findProperty("gpr.key")
      }
      content {
        includeGroup "dev.lpsmods.common"
      }
    }
}
```

Choose the matching dependency in each module's `dependencies` block.

```groovy
// Shared module using Mojang mappings
compileOnly "dev.lpsmods.common:lpsm_common-common-1.21.1:1.0.0"

// Fabric with Loom
modImplementation "dev.lpsmods.common:lpsm_common-fabric-1.21.1:1.0.0"

// NeoForge with ModDevGradle
implementation "dev.lpsmods.common:lpsm_common-neoforge-1.21.1:1.0.0"
```

Each loader jar contains the shared classes and initializes Common automatically.
Install the matching loader jar alongside your mod and declare `lpsm_common` as a
required dependency. Fabric also needs Fabric API. See the example descriptors in
[Fabric](fabric/src/test/resources/fabric.mod.json) and
[NeoForge](neoforge/src/test/resources/META-INF/neoforge.mods.toml).

## Run the example

Run `./gradlew :fabric:runClient` or `./gradlew :neoforge:runClient`.
Both runs include the shared example in `common/src/test` and the loader's own
`src/test` entrypoint. Example files stay out of the published jars.

In Creative mode, open the **Example** tab to find the Guide Book. In IntelliJ,
use the `fabric.test` module for Fabric runs so Framework and the example load.

## Guide pages

To supply your own page, put `{"title":"Getting started"}` in
`data/<mod_id>/page/intro.json`. After joining a world, look up
`GuidePageManager.PAGES.get(ResourceLocation.fromNamespaceAndPath("your_mod", "intro"))`.
The result is null for missing or invalid pages. Read it again after a data pack reload.

See [home.json](common/src/test/resources/data/lpsm_example/page/home.json) for a complete example.
Only `title` is required. The loader also accepts the old `name` field.
Pages default to an empty body, no icon, no buttons or keywords, and `hidden: false`.
Icons use resource locations. A path without a namespace uses Minecraft's textures.

`buttons` accepts page IDs, inline button objects, or both in display order.
For example, `"buttons": ["lpsm_example:home", "lpsm_example:details"]` creates links
using each destination’s title and icon. The page icon appears only on buttons linking to that page. Missing and hidden destinations are skipped.
For a custom label or condition, use an inline button with
`"click_event": {"action":"open_page","page_id":"lpsm_example:home"}`.

Page buttons default to a centered two-column grid with 150-pixel buttons. The grid
reserves extra space for icons and reduces button width or column count to fit.
Use these optional page fields to customize it and the footer label.

```json
{
  "title": "Guide",
  "button_layout": { "columns": 1, "width": 200, "alignment": "center" },
  "buttons": ["my_mod:blocks", "my_mod:items"],
  "done_text": "Close guide"
}
```

Set `columns` to 1–4, `width` to 52–1024 pixels per button, and `alignment` to
`left`, `center`, or `right`. Search and bookmark results use the current page's layout.
Explicit `button` and `row` blocks inside `contents` keep their own layout.
`done_text` accepts a Minecraft text component and defaults to the localized Done label.
The button still closes the guide.

Each inline button requires a `label`. Its icon, click event and predicate ID are optional.
Margins default to zero and dividers default to false.
Page `show_event` and `close_event` and button `click_event` use Minecraft 1.21.1
text clicks, for example `{"action":"suggest_command","value":"/help"}`.
Supported actions are `open_url`, `run_command`, `suggest_command`, `copy_to_clipboard`,
and `change_page`. The value is always a string, including book page numbers.
Minecraft disallows serialized `open_file` events. Guide links use `open_page` with
a `page_id`. The old `url` and `command` payloads remain readable.
Explicit button and rich text clicks trigger actions. The reader uses Minecraft's link and
command handling, including the player's link settings. Command values should start
with a slash. A button's `change_page` scrolls by viewport heights, starting at 1.
The reader does not run `show_event` or `close_event` automatically.

Use `page.visibleButtons(GuidePageManager.viewer)` on the client to filter legacy buttons.
The reader refreshes when the server sends new [predicate results](#conditions).

## Guide book page IDs

The `lpsm_common:page_id` component stores a resource ID on an item stack.
Minecraft saves the ID and syncs it to clients. The server loads pages from data packs
and sends the complete set on join and after `/reload`. Keep icon textures in resource packs
under `assets/<namespace>/textures/`.

```java
var home = ResourceLocation.fromNamespaceAndPath("lpsm_example", "home");
var book = new GuideBookItem(home); // Default page for this item
stack.set(CommonDataComponents.PAGE_ID, home); // Override one stack
var pageId = stack.get(CommonDataComponents.PAGE_ID); // null when absent
```

Right-click the example guide book to open the reader. Use the mouse wheel,
Page Up / Page Down, Home / End or the scrollbar for long pages. Use Back or Backspace
to return to the previous link, and Done or Escape to close the reader.
Missing page IDs still show a red action-bar error.
Other items can store the component and provide their own use behavior.

```mcfunction
/give @s lpsm_example:guide_book[lpsm_common:page_id="lpsm_example:home"]
```

## Per-book navigation

Set the optional `lpsm_common:navigation` component on the book stack alongside
`lpsm_common:page_id`. Every omitted option defaults to true. For example, this
book starts at home on every use and hides search and both bookmark controls.

```mcfunction
/give @s lpsm_example:guide_book[lpsm_common:page_id="lpsm_example:home",lpsm_common:navigation={search:false,bookmark:false,favorites:false,remember_last_page:false}]
```

| Option | Controls |
| --- | --- |
| `back` | Back button, Backspace and mouse back |
| `forward` | Forward button and mouse forward |
| `home` | Button returning to the book's starting page |
| `search` | Search button, Ctrl+F and filtering the bookmarks list |
| `bookmark` | Star button for adding or removing a bookmark |
| `favorites` | Button opening the saved bookmarks list |
| `done` | Done button. Escape always works. |
| `mouse_buttons` | Side-button shortcuts for enabled history actions |
| `remember_last_page` | Saving and restoring the last page and scroll position |

Use `GuideNavigation` from `dev.lpsmods.common.data` to set book defaults or
override an individual stack.

```java
var navigation = new GuideNavigation(Map.of(
        GuideNavigation.Option.SEARCH, false,
        GuideNavigation.Option.BOOKMARK, false));
var book = new GuideBookItem(home, navigation);
stack.set(CommonDataComponents.NAVIGATION, navigation);
```

Settings apply throughout the book, including linked pages. They control the
reader interface only. Explicit page links and `/guide open` remain available.

## Rich guide pages

Open `/guide open lpsm_example:example` in the development client to try the
[showcase](common/src/test/resources/data/lpsm_example/page/example.json).
Associate [guide-page.schema.json](schemas/guide-page.schema.json) with
`**/data/*/page/**/*.json` in your IDE for completion. The reader displays
`body`, then `contents` in order, then legacy `buttons`. All three are optional.

```json
{
  "title": "Crafting",
  "icon": { "item": "minecraft:crafting_table" },
  "contents": [
    {"type": "heading", "text": "Materials", "alignment": "center"},
    {"type": "recipe", "recipe": "minecraft:crafting_table"},
    {"type": "button", "label": "Home", "page": "my_mod:home"}
  ]
}
```

| Block type | Fields and behavior |
| --- | --- |
| `text`, `heading` | `text` accepts Minecraft components with click and hover styles. `scale` ranges from 1 to 3. |
| `divider` | Draws a horizontal rule. |
| `spacer` | Adds vertical space. Optional `height` accepts 1–1024 pixels and defaults to 8. |
| `image` | Set `texture` to a full texture ID and provide `width` and `height` in GUI pixels. |
| `entity` | Set `entity` to a living entity ID such as `minecraft:armor_stand` or use `minecraft:player` for the current player. The model follows the cursor. The square preview defaults to 64 pixels (`size` 8–128) and centered `alignment`. |
| `item`, `preview` | Set `item` to an item or block item ID and `size` to 8–128. Drag a preview horizontally to rotate the model. |
| `recipe` | Set `recipe` to a crafting recipe ID. Uses client-synced ingredients and result. Alternatives cycle each second. |
| `section` | Provide a `title` and nested `contents`. Set `collapsed` to false to start expanded. |
| `table` | `rows` contains arrays of up to eight text components. |
| `infobox` | A bordered card with a title, optional preview, and wrapping label/value rows. |
| `button`, `row` | Use inline button fields or supply a row of one to four `buttons`. Narrow rows stack vertically. |

Text, headings, images and items support `alignment` values `left`, `center` and `right`.
Place an infobox before the blocks you want to wrap around it in a page or section's
`contents`. It inherits the page title and icon. Override `title` or `preview` to feature another subject.
The title, labels and values accept Minecraft text components.

```json
{
  "type": "infobox",
  "title": "Creeper",
  "preview": { "entity": "minecraft:creeper" },
  "rows": [
    { "label": "Health", "value": "20" },
    { "label": "Behavior", "value": { "text": "Hostile", "color": "red" } }
  ]
}
```

The box defaults to `right` alignment and a `width` of 160 pixels (80–1024).
Following content flows beside it with a 12-pixel gap. Paragraphs expand to full width
below the box. If fewer than 128 pixels remain for text, content starts below the box.
Use `left` or `center` alignment to keep the box on its own row. Preview `size` defaults to 80 pixels
(8–128). Both dimensions shrink to fit the available space. The preview accepts any icon format.

Pages and buttons accept a texture path or exactly one model ID in `icon`.

| Icon | Example |
| --- | --- |
| Texture | `"icon": "minecraft:textures/block/stone.png"` |
| Item | `"icon": { "item": "minecraft:paper" }` |
| Block in its default state | `"icon": { "block": "minecraft:stone" }` |
| Living entity or current player | `"icon": { "entity": "minecraft:creeper" }` |

Use `minecraft:player` for the current player. Blocks without a standard model use their
item form when available. A button's direct `item` field still takes priority over `icon`.
Buttons support `page` as shorthand for an open-page click, plus `tooltip`, `badge`,
`confirm` and integer RGB `color` and `background` values. An explicit `click_event` takes precedence.
Click an item or recipe slot to request recipes from EMI, REI or JEI, in that order.
Right-click a rotatable preview to do the same. These mods are optional.

### Conditions

Set a page or button's `condition` to a Minecraft data-pack predicate ID to control
visibility. A button's `enabled` predicate keeps the button visible but disables
interaction when it fails. Omit either field for unrestricted behavior.

```json
{
  "label": "Items",
  "page": "lpsm_example:items",
  "condition": "lpsm_example:overworld_reader",
  "enabled": "lpsm_example:creative_or_stick",
  "disabled_tooltip": "Carry a stick or switch to creative mode."
}
```

Place predicates in `data/<namespace>/predicate/<path>.json`. See
[creative or carrying a stick](common/src/test/resources/data/lpsm_example/predicate/creative_or_stick.json)
and [non-spectator in the Overworld](common/src/test/resources/data/lpsm_example/predicate/overworld_reader.json).
The old guide-specific flag objects must be replaced with predicate IDs.
For Java data generation use `new GuideCondition(ResourceLocation.parse("my_mod:reader"))`.

The server evaluates each distinct ID for each player on sync and every ten ticks,
with the reader as `this` and their position as the origin. Missing predicates fail
the check. Test the same context in game with
`/execute as @s at @s if predicate lpsm_example:creative_or_stick`.
These checks control the interface only. All page definitions are synced and commands
must enforce their own permissions.

### Navigation and tools

- Ctrl+F searches accessible, non-hidden pages by ID, translated title, text, labels and keywords.
  Escape returns to the page. The star toggles a bookmark and the list button shows bookmarks.
- Use the footer or mouse side buttons to move back and forward. The home button opens
  the book's starting page. Reopening a book restores the last page and scroll position.
  Data is local to the player and book ID in `config/lpsm_common/`.
- `/guide list` lists non-hidden page IDs. `/guide open <page>` opens an exact page.
  `/guide open <page> <player>` and `/guide validate` require permission level 2.
  Validation reports page decode errors and missing links from the last reload.
  Missing textures are logged on the client when pages sync.
- Extend [GuidePageProvider](common/src/main/java/dev/lpsmods/common/data/GuidePageProvider.java),
  implement `generate` with `add.accept(id, page)` for each page and register it with your
  loader's data generator. It writes `data/<namespace>/page/<path>.json` through the page codec.
- Use matching library builds on client and server for the new condition sync packet.
