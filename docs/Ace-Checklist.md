# Ace — CIT 240 game checklist

[Team implementation plan](ImplementationPlan.md)

## Message to copy

> You’ll build the daily actions: food, water, stepping outside, chatting, doomscrolling, and resting. Start with one recovery action so Francis and Von can get the first playable turn working. Then finish the other actions and check how rest behaves around noon and at zero energy.

## Checklist

- [x] Confirm action names, costs, stat changes, and the sleep cutoff with Francis.
- [x] Implement one recovery action in `PhysiologicalTask` first and hand it off for the initial playable turn.
- [ ] Complete `PhysiologicalTask` and `SocialTask` with the agreed stat effects and energy requirements.
- [ ] Implement `SleepTask` using the agreed nap and overnight rules. Let the game engine handle day rollover.
- [ ] Verify an action’s time and stat effects, social action blocking at zero energy, and recovery at zero energy. Check rest just before noon and at noon.
- [ ] Give Von the action groupings for room controls and send Jules the test inputs, expected results, actual results, and pass/fail status.
- [ ] Prepare my own reflection and self/peer evaluation. Rehearse my speaking part and questions about my contribution.
