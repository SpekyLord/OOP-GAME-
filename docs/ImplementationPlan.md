# CIT 240 game implementation plan

**Project:** A Java 17 Swing RPG about getting through a five-day semester break as an ICT student. Each turn trades time and personal needs against coursework. The first playable version is one bedroom, five stats, one assignment interaction, basic recovery actions, and three endings. Add presentation polish after the full five-day loop is playable.

## Team ownership

| Member | Owns | Ready to merge when |
| --- | --- | --- |
| **Francis — lead programmer** | `Stat`, `Player`, `Task`, `TaskBlockedException`, `Game`, and `Ending`. Implement stat limits, action dispatch, time and daily drain, bathroom events, ending rules, and the core checks in `tests/GameTest.java`. Agree on the shared interfaces up front, integrate the branches, and run the release build. | The engine can run a complete game without Swing. The team can demonstrate stat limits, a blocked task, day rollover, and all three endings with repeatable inputs. |
| **Mesiah — coursework and puzzles** | `CodeTask` and its `Asker` interface. Write a small original pool of Java questions, check answers, apply wrong-answer penalties, and award work after a completed puzzle. Verify the cases with a scripted answer source and give Von the prompts needed for the Swing dialog. | Correct, wrong, and canceled attempts have agreed results, and a finished assignment cannot be counted twice. |
| **Ace — daily actions and recovery** | `PhysiologicalTask`, `SocialTask`, and `SleepTask`. Implement food, water, stepping outside, chatting, doomscrolling, and clock-dependent rest. Work with Francis on costs and effects. Verify the nap boundary, sleep at zero energy, and regular action behavior. | Each action demonstrates a clear stat or time tradeoff, and rest can recover a player at zero energy. |
| **Von — Swing and art integration** | `Main` and `GameWindow`. Build the clickable bedroom, action menus, five bars, clock, event log, puzzle and bathroom dialogs, and ending view. Load Jules’s art with aspect ratio preserved and provide a fallback if an image is unavailable. | Starting from `Main`, a player can complete the full game through the GUI and understand why blocked actions and endings occur. |
| **Jules — art and documentation** | Own the report, final UML, screenshots, slides, demo outline, and art inventory/credits. Assemble the test table from the results the programmers provide and prepare the submission package with Francis. Present the design or visual art during the defense. | The report and slides reflect the integrated game. The UML matches actual class declarations and relationships, and the test table records observed results. |

Francis owns the largest coding share and approves changes to shared game interfaces. Each coder owns the checks for their feature and sends Jules the input, expected result, actual result, and pass/fail status. Each member writes and submits their own reflection and self/peer evaluation and presents a part during the defense.

## Rules to agree on in the kickoff

These are proposed defaults for the first playable version. Tune thresholds after the first full playthrough.

- Start day 1 at 08:00. Represent all five stats on a 0–100 scale, with a higher value always better. The hunger bar should make clear that a higher value means the character is more fed.
- A completed action applies its effects, advances the clock, and applies time-based drain. Advance to the next morning when the character sleeps at noon or later, or passes out upon reaching midnight. Rest before noon is a nap. If a nap crosses noon, it remains a nap because its type is decided when it starts.
- At zero energy, block social and coding actions with `TaskBlockedException` before any game state changes. Food, water, and sleep remain available. Handle the exception in the window and show the reason.
- Code puzzles use three outcomes. A correct answer advances the attempt, a wrong answer reduces sanity and motivation, and cancellation ends the attempt without awarding work. Agree on whether cancellation consumes time and whether wrong-answer penalties already incurred are retained. Track finished assignment IDs to prevent repeat credit.
- End immediately at zero sanity, otherwise score the run when day 5 finishes. Suggested starting thresholds are at least three finished assignments for deadlines met and all five stats at least 50 for healthy. **SIGNAL: CONNECTED** requires both, **ANOTHER DAY** requires deadlines met with lower stats, and **BURNED OUT** applies at zero sanity or if deadlines are missed.
- Roll bathroom events only after a successful, nonterminal action. Keep the random source controllable in tests so both choices can be verified. The first version can use a dialog without a kitchen scene.

## Integration order

1. **Agree on interfaces.** Francis and the coders settle how `Game.run(Task)` reports results, how a task gets the current hour, how puzzle cancellation reaches the engine, and who owns mutable state. `Player` owns private stat values, `Game` owns the clock and ending logic, and Swing asks for input and displays the result. Put the stat and task contracts in place first so work can proceed in parallel.
2. **Get one turn playable.** Francis integrates one Ace recovery action with the engine. Von connects a basic Swing button to it. Confirm that the action updates the clock, a bar, and the log. Jules can draft the project overview, scope, use cases, and art credits at this point.
3. **Complete the five-day loop.** Integrate daily actions, coding puzzles, sleep, bathroom events, and endings. Use the imported character expressions and two ending illustrations. Use a text panel for **ANOTHER DAY** and labeled controls or simple drawn shapes for the room until backgrounds are available.
4. **Run and document the final build.** Use Java 17 from the repo root. Run the assert-based tests and at least one full Swing playthrough. Give Jules the final code and observed results for the UML, screenshots, and report, then rehearse the seven-minute presentation and eight-minute panel Q&A.

```powershell
javac -encoding UTF-8 -d out src/*.java tests/GameTest.java
java -ea -cp out GameTest
java -cp out Main
```

### Acceptance checks

| Area | Checks to record |
| --- | --- |
| State and actions | Stats clamp at 0 and 100. An energy-blocked action leaves the clock and stats unchanged. A permitted recovery action works at zero energy. |
| Clock | A nap stays on the same day. Sleep at noon advances to 08:00. Reaching midnight also advances the day. Finishing day 5 ends the run. |
| Coursework | Correct answers complete work, wrong answers apply the agreed penalty, cancellation awards no credit, and retrying a finished assignment adds no credit. |
| Events and endings | Force each bathroom choice and verify its effects. Trigger all three endings with known states, including zero-sanity burnout. |
| GUI | Launch from the repo root. Check action menus, clock, bars, log, puzzles, bathroom dialog, and ending views, including the text-only neutral ending. |

## Course requirements and handoff

The rubric allocates 30 points to the OOP design, 20 to functionality, 10 to code quality, 20 to documentation and UML, and 20 to the presentation. Use `Player` and controlled stat changes to show encapsulation. Use abstract `Task` and its subclasses to show abstraction, inheritance, and polymorphism in actual game play. Demonstrate the zero-energy exception, an appropriate collection such as `EnumMap` for stats, and in-memory state. Swing is the planned bonus GUI.

The report needs the overview, requirements, OOP design and matching UML, implementation and screenshots, observed test results, individual reflections/contributions, appendix, references, and AI-use disclosure. Have a source ZIP and repo link ready alongside the report, slides, and individual evaluations. The assignment limits AI use to learning and debugging and requires the team to write and explain the submitted core logic. Record the actual assistance used in the disclosure. The dates in the assignment have passed, so use the current instructor-confirmed schedule for milestones.
