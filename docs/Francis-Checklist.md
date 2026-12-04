# Francis — CIT 240 game checklist

[Team implementation plan](ImplementationPlan.md)

## Message to copy

> I’ll lead the coding and own the shared game engine: player stats, task rules, the five-day clock, bathroom events, and endings. I’ll agree on the shared interfaces with everyone first, get one recovery action working with Ace and Von, then integrate the rest and run the final build.

## Checklist

- [ ] Agree with Ace, Mesiah, and Von on how `Game.run(Task)` reports a completed, blocked, or canceled action. Confirm sleep rollover, puzzle cancellation, and ending rules before the features depend on them.
- [x] Implement `Stat` and `Player`. Keep stats private, clamp changes to 0–100, and expose the state the game needs.
- [x] Implement abstract `Task` and `TaskBlockedException`. Reject energy-dependent actions at zero energy before applying any effects.
- [ ] Implement `Game` and `Ending`. Handle action effects, the clock, stat drain, day rollover, bathroom choices, and the three endings.
- [ ] Integrate one of Ace’s recovery actions and have Von connect it to the GUI. Verify the clock, stat bar, and log update.
- [ ] Integrate the remaining actions and puzzles, then run `GameTest` with assertions enabled. Cover stat limits, blocked actions, day rollover, bathroom choices, and all endings.
- [ ] Run a complete Swing playthrough and give Jules the final code and observed test results for the report and UML.
- [ ] Prepare my own reflection and self/peer evaluation. Rehearse my speaking part and questions about my contribution.
