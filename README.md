# Arcane Compass & Digital Level

This project shows how to build a **sensor driven compass and digital level** in  
**Jetpack Compose (Material 3)**.

## Features

- **Compass**
  - Uses the **magnetometer** and **accelerometer** to compute a heading.
  - Heading is displayed numerically in degrees with a cardinal direction label.
  - A **rotating needle** is rendered on a Compose `Canvas`.

- **Digital Level**
  - Uses the **gyroscope** to estimate **roll** and **pitch**.
  - Shows roll and pitch in degrees.
  - Displays a playful **bubble level** for both horizontal and vertical tilt.

- **Fun UI**
  - Card based layout with bright accent colors.
  - Circular compass with a red needle and north marker.
  - Bubble that slides as the device tilts for the level.
