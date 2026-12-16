# Djul

Flag redemption mod for seasonal events. Players submit flags for numbered days and receive the configured item rewards. Each day's flag can only be claimed once per player (with no cooldown between claiming different days).

## Commands

- `/djul <day> <flag>` — Hashes `<flag>` with SHA-256 and checks it against the configured hash for `<day>`. If it matches, the player hasn't claimed that day yet, and they have enough inventory space, the configured reward items are added to their inventory.
- `/djul-reload` (OP / `djul:reload`) — Reloads `config/djul.yml` (validating items and components) and `<world>/djul-claims.yml`. If the config has errors, the previous working config stays active.

## Configuration (`config/djul.yml`)

Created automatically on first start:

```yaml
days:
  1:
    hash: "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
    rewards:
      - item: "minecraft:diamond"
        count: 5
      - item: "minecraft:golden_apple"
  2:
    hash: "a665a45920422f9d417e4867efdc4fb8a04a1f3fff1fa07e998e86f7f7a27ae3"
    rewards:
      - item: "minecraft:netherite_sword"
        count: 1
        components:
          minecraft:custom_name: "Julsvärd"
          minecraft:enchantments:
            minecraft:sharpness: 5
```

- `days`: Map of integer day numbers to day entries.
- `hash`: 64-character hex SHA-256 digest of the UTF-8 flag string (case-insensitive).
- `rewards`: List of items (`item` registry ID, optional `count` defaulting to `1`, optional Minecraft `components` map).

## Claims Storage (`<world>/djul-claims.yml`)

Per-player claimed days are stored in a standalone file inside the world folder (`<world>/djul-claims.yml`), keyed by player UUID:

```yaml
claims:
  00000000-0000-0000-0000-00000000a11c:
  - 1
  - 2
```

When removing the mod after the event, simply delete `config/djul.yml` and `<world>/djul-claims.yml`.
