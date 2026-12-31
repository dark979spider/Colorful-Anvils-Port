# Colorful Anvils

A Fabric mod that lets players use formatting codes when renaming items in an anvil. It is an unofficial port of [Colorful Anvils](https://modrinth.com/mod/colorfulanvils) by rogi27 to newer Minecraft versions.

## Features

- Color and style codes: `&0`-`&9`, `&a`-`&f`, `&k`, `&l`, `&m`, `&n`, `&o`, `&r`
- Hex colors: `&#RRGGBB` and the short form `&#RGB`
- Color and style tags such as `<red>`, `<bold>`, `<i>` and `<#ff8800>`
- Gradients with hex codes or color names: `<gradient:#ff0000:#00ff00>Text</gradient>`, `<gradient:red:gold>Text</gradient>`
- Rainbow text: `<rainbow>Text</rainbow>`
- Lore lines, separated by `|`: `Fire Sword|&7First line|&7Second line`
- `&&` and `||` type a literal `&` or `|`
- The anvil name length limit is raised to 32767 characters
- Only color and style tags are accepted. Click, hover, insert, selector and similar tags are shown as plain text.
- Repairing or enchanting a named item keeps its name when the name box is left unchanged

## Commands

| Command | Default access | Description |
|---|---|---|
| `/colorfulanvils help` | everyone | List the commands you can use |
| `/colorfulanvils colors` | everyone | Show every color and format code |
| `/colorfulanvils preview <text>` | everyone | Preview formatted text in chat |
| `/colorfulanvils clear` | everyone | Remove the name and lore from the held item |
| `/colorfulanvils removelore [line]` | everyone | Remove the last lore line, or one by number |
| `/colorfulanvils apply <text>` | operators | Format the held item, with `name\|lore` support |
| `/colorfulanvils addlore <text>` | operators | Add one lore line to the held item |
| `/colorfulanvils setlore <line> <text>` | operators | Replace one lore line by number |
| `/colorfulanvils reload` | operators | Reload the config file |

Each command can also be controlled with a permissions mod using the node `colorfulanvils.command.<name>`.

## Configuration

The config file is `config/colorfulanvils.json`. It is created on first start. If the file contains a mistake, it is left unchanged, the previous settings stay active and the error is written to the server log.

| Option | Default | Description |
|---|---|---|
| `enableColors` | `true` | Allow `&0`-`&f` color codes and color tags |
| `enableFormatting` | `true` | Allow `&k`-`&o` and `&r` style codes and style tags |
| `enableHexColors` | `true` | Allow `&#RRGGBB`, `&#RGB` and `<#RRGGBB>` |
| `enableGradient` | `true` | Allow `<gradient>` tags |
| `enableRainbow` | `true` | Allow `<rainbow>` tags |
| `enableLore` | `true` | Allow lore lines |
| `loreSeparator` | `"\|"` | Text that separates the name from lore lines |
| `maxLoreLines` | `10` | Maximum lore lines per item, from 1 to 256 |
| `stripNameItalic` | `false` | Remove the italic style Minecraft adds to renamed items |
| `usePermissions` | `false` | Check the permission nodes below with a permissions mod |
| `usePermission` | `"colorfulanvils.use"` | Node for using any formatting |
| `lorePermission` | `"colorfulanvils.lore"` | Node for adding lore |
| `gradientPermission` | `"colorfulanvils.gradient"` | Node for gradients |
| `rainbowPermission` | `"colorfulanvils.rainbow"` | Node for rainbow text |

## Supported versions

| Minecraft | Jar | Fabric Loader | Java |
|---|---|---|---|
| 1.21.8 - 1.21.11 | `colorfulanvils-<version>+1.21.8-1.21.11.jar` | 0.16.0 or newer | 21 |
| 26.1 - 26.1.2 | `colorfulanvils-<version>+26.1-26.1.2.jar` | 0.18.0 or newer | 25 |
| 26.2 | `colorfulanvils-<version>+26.2.jar` | 0.19.0 or newer | 25 |
| 26.3 | `colorfulanvils-<version>+26.3.jar` | 0.19.0 or newer | 25 |
| 26.4 - 26.4.1 | `colorfulanvils-<version>+26.4-26.4.1.jar` | 0.19.0 or newer | 25 |

Each jar only loads on the Minecraft versions it was built for.

## Requirements

- Fabric Loader
- Fabric API
- Text Placeholder API and Fabric Permissions API are included in the jar

The mod works on servers and in single player. Players joining a server do not need it installed, but the raised name length limit only applies to players who have it.

## Building

Each supported Minecraft version has its own source folder under `branches/`. The build script copies one of them into the project root and builds it.

```
.\build-one.ps1 26.4
```

Replace `26.4` with the name of any folder in `branches/`. The finished jar is copied to the project root. The version is read from that folder's `gradle.properties`.

Requires Windows PowerShell and JDK 25. The 1.21.8 - 1.21.11 jar is compiled for Java 21.

## License

MIT. See [LICENSE](LICENSE).
