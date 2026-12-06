# OOP-GAME-

CIT 240 Object-Oriented Programming final output: a Java Swing slice-of-life RPG about an ICT student
getting through five days of modular learning before the semester break. Balance hunger, hydration, energy, motivation and sanity while finishing
assignments. Three endings: SIGNAL: CONNECTED, ANOTHER DAY, BURNED OUT.

Run from the repo root with JDK 17. Choose **Play** to select a program, or **Settings** to adjust the soundtrack.

```powershell
javac -encoding UTF-8 -d out src/*.java
java -cp out Main
```

See the [asset inventory](assets/README.md) for the room art, program portraits, and music.

```
OOP-GAME-/
├── README.md
├── src/
│   ├── Main.java                  entry point
│   ├── GameWindow.java            Swing GUI (clickable bedroom, bars, log)
│   ├── Game.java                  clock, days, rules, endings logic
│   ├── Player.java                encapsulated stats
│   ├── Stat.java                  enum of the 5 stats
│   ├── Task.java                  ABSTRACT parent of all actions
│   ├── PhysiologicalTask.java     eat / drink / go outside
│   ├── SocialTask.java            chat / doomscroll
│   ├── SleepTask.java             nap or sleep to next day
│   ├── CodeTask.java              coding puzzles, assignments, study
│   ├── TaskBlockedException.java  custom exception (0 energy)
│   └── Ending.java                enum of the 3 endings
├── tests/GameTest.java            assert-based checks
├── docs/                          UML.md, Documentation.md, Presentation.md
└── assets/                        characters, backgrounds, items, ui (see assets/README.md)
```
