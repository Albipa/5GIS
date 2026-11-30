## Legacy code (HIGH PRIORITY RULE)
The course exercises produced legacy code, located in /legacy (read-only reference; copy
into src/ only via the process below). The assignment says to "modify or extend the algorithms
implemented in the exercises", so REUSE LEGACY CODE WHENEVER POSSIBLE instead of writing new code.

## Data model (KEEP IT SIMPLE)
The whole city is ONE raster ("city"): value 0 = street/open ground, value > 0 = building roof
height in metres above ground. Ground is flat. nodata = outside the map. Heights are quantised to
floorHeight (default 3 m) and are always >= 1 floor. The grid IS the surface model (DSM) used by the
later viewshed. Do NOT create terrain, landclass, blockId or DSM layers. Building IDs, if ever
needed, are derived by connected-component labelling of non-zero cells.
The Project holds named layers, but for now there is only "city". Later tools add "coverage" etc.
Everything else in this file (Java, Swing, Locale.ROOT, seeded Random, SwingWorker, legacy
rules) is unchanged.