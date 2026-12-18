# Meu's Mods

Small vanilla tweaks for Minecraft (Fabric). Each feature lives on its own and can be turned off in the config, so you keep only what you like.

> *Meu* is Portuguese for *mine*: these are my mods. It also sounds like a cat's *mew*.

## Features

### Copper Golem that knows where things go

In vanilla, the Copper Golem grabs a stack from the copper chest and wanders from chest to chest, opening each one to check whether that item belongs there. With Meu's Mods it already knows:

- **Straight to the right chest.** The golem reads the chests around the copper chest without opening them and walks directly to the one that already holds that item.
- **Similar items stay together.** If no chest has that exact item, it looks for one with items of the same kind, in this order:
  1. the same item;
  2. the same category, from the game's item tags (an enchanted book goes with books, a zombie head with mob heads, stripped logs with logs);
  3. the same kind in the name (`…_head`, `…_planks`, `…_wool`);
  4. the same material in the name (an oak door goes with oak things).
- **Several stacks per trip.** When more than one stack goes to the same chest, it carries them together (4 stacks by default).
- **Hurries when there's a lot to put away.** With many stacks waiting, it walks faster (up to 1.6×) and spends half the time at each chest.
- **Stays close to home.** With nothing to put away, it strolls within 5 blocks of the nearest copper chest instead of wandering off, and walks back if it ended up farther than that.
- **Nothing gets lost.** Items with no place to go stay in the copper chest. Empty chests are never picked, so they don't fill up with random items. If the golem dies or turns into a statue while carrying, everything it held drops.

It works with single and double regular chests within 15 blocks to each side and 5 blocks up or down from the copper chest. Stand next to a copper chest and run `/meu golem plan` to see where each stack would go, and why.

### Flat experience

In vanilla, every level costs more experience than the last one: level 0 to 1 takes 7 points, level 15 to 16 takes 37 and level 30 to 31 takes 112. With Meu's Mods every level costs the same, 7 points by default, so level 31 is as easy to reach from 30 as level 1 is from 0.

Spending levels follows the same rule: an enchantment that costs 3 levels takes the same amount of experience whether you're at level 5 or level 50. The experience bar works as usual.

## Requirements

- Minecraft 26.3
- Fabric Loader 0.20.1 or newer
- [Fabric API](https://modrinth.com/mod/fabric-api)
- Java 25

Install it on the server, or just in your game for single player. All of its logic runs on the server side.

## Configuration

`config/meusmods.json` is created the first time the game opens. Change it and run `/meu reload`, or restart.

```json
{
	"copper_golem": {
		"enabled": true,
		"horizontal_radius": 15,
		"vertical_radius": 5,
		"stacks_per_trip": 4,
		"group_similar_items": true,
		"hurry_when_busy": true,
		"idle_radius": 5
	},
	"flat_experience": {
		"enabled": true,
		"points_per_level": 7
	}
}
```

Every feature has an `enabled` field: set it to `false` to go back to vanilla behavior.

**`copper_golem`**

| Field | Default | What it does |
|---|---|---|
| `horizontal_radius` | 15 | How far from the copper chest, to each side, the golem looks for chests. |
| `vertical_radius` | 5 | How far up and down from the copper chest. |
| `stacks_per_trip` | 4 | How many stacks it carries at once when they go to the same chest. |
| `group_similar_items` | `true` | When off, items only go to chests that already hold the exact same item. |
| `hurry_when_busy` | `true` | When off, the golem keeps its normal speed and pace. |
| `idle_radius` | 5 | How far from the nearest copper chest the golem strolls when it has nothing to do. `0` goes back to vanilla wandering. |

**`flat_experience`**

| Field | Default | What it does |
|---|---|---|
| `points_per_level` | 7 | Experience points needed for each level. 17 is a middle ground; 46 reaches level 30 with about the same total as vanilla. |

## Commands

| Command | What it does |
|---|---|
| `/meu golem plan` | Shows, for the nearest copper chest, where each stack would go and why. |
| `/meu reload` | Reloads the config (operators only). |

## Compatibility

- Mods that rewrite the Copper Golem's item-carrying behavior, such as Better Copper Golem, conflict with the Copper Golem feature: both replace the same code. Use one or the other.
- Mods that only change how much experience you get work fine with flat experience.
- Mods that charge enchanting and anvil costs in points using the vanilla curve, such as Flat EXP Costs, don't break anything, but they're no longer needed: with flat experience, a level always costs the same. Their charges also stop matching the levels shown, so it's better to remove them.

## Building

With JDK 25 installed:

```
./gradlew build
```

The jar ends up in `build/libs/`.

## License

[MIT](LICENSE)
