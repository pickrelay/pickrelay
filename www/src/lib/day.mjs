// The sample day of the app's home screen (docs/화면-설계.md, screen 10): 48 alerts came, 6 of them were sent.
// Each mark is [how far through the day it came, in percent of the line; whether it was sent].
export const day = [
  [3.3, false], [4.2, false], [5.0, false], [5.8, false], [6.7, true], [7.5, false], [9.2, false], [10.0, false],
  [12.5, false], [14.2, false], [15.0, false], [15.8, true], [19.2, false], [22.5, false], [23.3, false], [25.0, false],
  [30.8, false], [32.5, false], [34.2, false], [38.3, true], [41.7, false], [44.2, false], [45.0, false], [45.8, false],
  [53.3, false], [56.7, false], [57.5, false], [58.3, true], [59.2, false], [60.0, false], [60.8, false], [61.7, false],
  [66.7, false], [68.3, false], [69.2, false], [73.3, false], [75.0, true], [76.7, false], [77.5, false], [78.3, false],
  [80.0, false], [85.0, false], [86.7, false], [87.5, false], [90.0, true], [90.8, false], [95.8, false], [97.5, false],
]

export const came = day.length
export const sent = day.filter(([, wasSent]) => wasSent).length
