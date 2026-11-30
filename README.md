# 5GIS
Optimal 5G tower planner

## Overall Architecture

<img width="1511" height="1384" alt="image" src="https://github.com/user-attachments/assets/b0e16e0e-20cf-4051-925d-179d89ce0b11" />

MainFrame keeps the input Layers and the selected Stations, and calls SitePlanner when the user clicks run.
SitePlanner only reads the layers. It creates candidate Stations, fills in each one's coverage, and returns the best K. It also builds the coverage map as a new Layer and computes the covered population percentage.
Exporting needs no extra class. The coverage map uses Layer.save(), and the station CSV is a short loop inside exportResults().
