# Mystery Lunch

Every in-game day you get one **Mystery Lunch Box**. You only find out what's inside after you eat it.

Will it be a decent meal, a bad case of food poisoning, or the best lunch you've ever had?

## Features

- One lunch box per player, every in-game day
- Seven possible outcomes, from deadly to incredibly overpowered
- Fully configurable odds
- Custom death message and chat announcements

## Outcomes

| Outcome | Default chance | What happens |
|---|---|---|
| Deadly poison | 20% | You lose 1 heart per second until you die. Only a Totem of Undying can save you. |
| Food poisoning | 70% | Restores some hunger, but gives Poison for 1 hour. Drink milk to cure it. |
| Empty meal | 3% | Restores no hunger. |
| Spoiled | 5% | Restores some hunger, but makes you hungry again quickly. |
| Normal | 1.5% | An ordinary meal. |
| Full | 0.4% | Fills hunger and saturation completely. |
| Jackpot | 0.1% | A large set of buffs for 5 minutes. |

Deadly poison and the jackpot are announced in chat. Creative players are immune to deadly poison.

## Requirements

- Minecraft 26.3
- Fabric Loader 0.20.1+
- Fabric API

Install on **both client and server**.

## Configuration

`config/mysterylunch.json` is created on first launch.

```json
{
  "weights": {
    "deadly_poison": 20,
    "poison": 70,
    "no_hunger": 3,
    "rotten": 5,
    "normal": 1.5,
    "full": 0.4,
    "all_buffs": 0.1
  }
}
```

These are **weights**, not percentages: chance = weight ÷ total weight, so they don't need to add up to 100.

- Negative weights count as 0.
- Missing entries use the default weight.
- If the file is broken or all weights are 0, the defaults are used and your file is not overwritten.

Run `/mysterylunch reload` after editing (requires cheats or operator permission).

The lunch box is also available in the **Food & Drinks** creative tab.

---

*This mod is a work of fiction.*