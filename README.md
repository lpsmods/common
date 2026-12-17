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
        url = uri('D:/Projects/Minecraft/common/1.21.1/build/repo')
        content { includeGroup 'dev.lpsmods.common' }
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

Each inline button requires a `label`. Its icon, click event and condition object are optional.
Margins default to zero and dividers default to false.
Page `show_event` and `close_event` and button `click_event` use Minecraft 1.21.1
text clicks, for example `{"action":"suggest_command","value":"/help"}`.
Supported actions are `open_url`, `run_command`, `suggest_command`, `copy_to_clipboard`,
and `change_page`. The value is always a string, including book page numbers.
Minecraft disallows serialized `open_file` events. Guide links use `open_page` with
a `page_id`. The old `url` and `command` payloads remain readable.
Only explicit button clicks trigger actions. The reader uses Minecraft's link and
command handling, including the player's link settings. Command values should start
with a slash. `change_page` selects a numbered sheet of the current page, starting at 1.
The reader does not run `show_event` or `close_event` automatically.

Use `page.visibleButtons(GuideCondition.Viewer.of(player))` for display and interaction.
Recompute the list when player state changes. The raw `buttons()` list includes hidden buttons.
An omitted condition or `{}` always matches. All specified flags must match.
Supported flags are `creative`, `spectator`, and `sneaking`. Unknown flags invalidate the page.

```json
{
  "label": "Creative tools",
  "condition": { "creative": true, "sneaking": false }
}
```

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
Page Up / Page Down, or the arrow buttons for long pages. Use Back or Backspace
to return to the previous link, and Done or Escape to close the reader.
Missing page IDs still show a red action-bar error.
Other items can store the component and provide their own use behavior.

```mcfunction
/give @s lpsm_example:guide_book[lpsm_common:page_id="lpsm_example:home"]
```
