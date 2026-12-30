# Rain map: edge cases

**A** = automated on a phone (`RainMapTest`), **U** = automated logic test (`RainRegionTest`, `HrrrRadarTest`, `RadarMotionTest`, `PrecipitationColorsTest`), **M** = check by hand

| | Case | Expected |
|---|---|---|
| | **Zoom and pan** | |
| A | Pinch out, then in | Rain covers the whole visible map each time |
| A | Pinch does not count as a time swipe | Time stays |
| A | Swipe does not move the map | Zoom and center stay |
| U | Every zoom level (4-11), away from the city | Loaded area always covers the view |
| M | Pan with two fingers until the city is off screen | Rain loads there, clock button still works |
| M | One finger on the clock button or time label, then pinch | Map zooms |
| M | Lift one finger after a pinch and keep moving | Time does not jump |
| M | Zoom and pan quickly many times | Old rain stays until new arrives, no result of an old view shows up |
| M | Zoom in to the maximum at current time | Live radar is still drawn |
| | **Time** | |
| A | Swipe past both ends of the forecast | Stops at now / last day |
| M | Swipe while meteograph is zoomed in | Meteograph follows the bar |
| M | Drag the hourly strip by hand, then swipe the map | Strip jumps back to the selected time |
| M | Leave the app with a time selected, return hours later | Time is not in the past |
| M | City in another time zone | Label, bar and strip show the same local time |
| | **Places** | |
| U | Date line (Fiji, Samoa), far north and south, equator | Valid coordinates, full coverage |
| M | First city with GPS before a position is found | No download for 0/0 |
| M | Switch cities while rain is loading | Rain of the other city is never shown |
| | **Snow** | |
| U | Colors of live radar converted to the common colors | Rain and snow keep type, strength and transparency |
| M | City with snow | Light blue area with its own scale in the meteograph, flake and mm of new snow in the hourly strip |
| M | Hour with rain and snow | Both amounts are shown |
| M | Snow in live radar, simulated radar and forecast | Blue, rain is green to red |
| M | Update from a version without snow data | No crash, snow appears after the next weather update |
| | **Network** | |
| M | Offline start with and without saved forecast | Saved rain, or "no rain data"; no crash |
| M | Offline, zoom out, back online | Loads by itself within a minute |
| M | Server error or rate limit (HTTP 503, 429) | Previous rain stays, retries after 5 s, then every minute |
| U | HTTP 429 with a minute, hour or day limit, 403, other errors | Limit is recognized with the right waiting time, other errors are not |
| A | Request limit of each service | One popup per service: which one, what is missing, when to try again |
| A | Limit is reported again, screen is rotated | No second popup within 10 minutes, open popup is still there |
| M | RainViewer not reachable | Forecast is shown for the current time |
| M | Background refresh | WiFi only, first city only |
| | **Simulated radar (HRRR, US only)** | |
| A | US city, select a time in the next hours | Sharp radar image, coarse forecast until it is loaded |
| A | Select a time after the last image (16-18 h ahead) | Forecast is shown |
| U | Region outside of the US, partly outside, across the date line | No image / clipped to the covered area |
| M | Server is just replacing the images by a newer run (hourly at about :50) | Every image belongs to the selected time |
| U | Rain between two hourly images | Moves instead of jumping or showing twice |
| M | Slide slowly across full hours, also zoomed in | No jump, no flicker |
| M | Map partly outside of the US (Canada, Mexico, ocean) | Forecast is shown there, no gap or overlap at the edge |
| M | Server slow or not reachable | Forecast is shown, new attempt after 20 s |
| M | Mobile network | Images are only loaded after selecting a time |
| | **Device** | |
| A | Landscape | Rain covers the wider map |
| M | Dark mode, large font, tablet, split screen | Readable, rain covers the map |
| M | 1 and 15 forecast days in settings | Swipe range matches the meteograph |

## Running

    ./gradlew testDebugUnitTest installDebug installDebugAndroidTest
    adb shell am instrument -w org.woheller69.omweather.test/androidx.test.runner.AndroidJUnitRunner

Do not use `connectedAndroidTest`: it uninstalls the app and its cities afterwards.
