# Storage transfers • 0.6.13

Use the same Utilities build on the server and clients. Existing MyAdvantage settings and mod ID are unchanged.

Press E in survival and click the blue button below the crafting output to deposit matching items directly into nearby storage. It uses the 27 main inventory slots only. Shift has no extra effect. The button follows the inventory when the recipe book moves it.

Open a vanilla chest, barrel, Ender chest or shulker box with an empty cursor. The label strip above the main inventory contains three buttons.

- Green up deposits matching items. Shift-click deposits all.
- Red down withdraws matching items. Shift-click withdraws all.
- Blue deposits matching items in the open container first and then into nearby ordinary chests and barrels, nearest first. Shift cannot change this to deposit all.

Matching uses item type and components, including custom names, damage and enchantments. A full stack qualifies even if a new slot is needed. The hotbar, offhand and armor are excluded from matching and transfers.

Nearby storage is limited to loaded containers within eight blocks of the player. Both halves of a double chest must qualify. The server checks locks, lids, unresolved loot tables, world restrictions and NeoForge right-click cancellation. Protection mods using other permission hooks need testing before multiplayer use. Remote shulkers, trapped chests, Ender chests, machines and modded inventories are excluded.

## In-game checks

1. Test a single and double chest at normal GUI scale and with JEI. Verify arrows leave the slots clickable and do not appear in Sophisticated Backpacks.
2. Use a full stack of oak logs and some empty slots. Carry more oak, named oak, spruce and a hotbar stack. Click up, then Shift-click up. Repeat in reverse with down.
3. Try depositing a shulker box into another shulker box. Verify it stays in the inventory. Repeat the transfer with a full chest and one nearly full stack.
4. Place matching items in two chests and a barrel. Verify the open chest gets priority, then nearest eligible storage. Check blocked lids, locked chests, double chests spanning the range limit and a chest nine blocks away.
5. On a test server, verify counts on both clients and after reopening storage. Test claim denial with a second account.
