# Siren Gemini release notes

Siren Gemini is a prototype edition of Siren with Google's on-device Gemini Nano AI and Google Play services (for the "turn on location" prompt). It needs a phone with Gemini Nano through Android AICore (for example Pixel 9 and 10); Settings > On-device AI says whether yours is supported. Everything runs on the phone; nothing is sent anywhere. It installs next to the regular open-source Siren. Newest first.

## 2.0.8 · Dec 21, 2026
- Uses less battery in the background: the map and screen timers now pause when you leave the app (Android was closing Siren for background CPU use).

## 2.0.7 · Dec 14, 2026
- Map: tap a spot on the history heatmap to see what was detected there (how often, first and last time); tap one for its details.

## 2.0.6 · Dec 8, 2026
- Tire sensors: after something loud on 315 MHz (like a key fob) turns the tire gain down, it now steps back up once it's quiet again.
- Stopping a scan no longer counts as a radio dropout in the check-up and problem report.
- Tire sensors are now saved to History (time, make, pressure, where you were), and never hidden by "Hide everyday".
- Settings > Radio: a note that some cars' tire sensors (Bluetooth ones, like newer Teslas) can't be detected.
- Start with your car: Siren can now ask for location "all the time", so scans your car starts get GPS (camera, hotspot and aircraft alerts, follow detection). Only asked when that feature is on.

## 2.0.5 · Dec 6, 2026
- Police aircraft from your own radio dongle (Settings > Aircraft, drones & radio > Aircraft from): it listens on 1090 MHz (ADS-B / Mode S) with no internet. Automatic (the default) uses the online feed and switches to the dongle when there's no connection; or choose online only or dongle only. The dongle hears aircraft within your antenna's reach, takes turns with the police bands and tire sensors, and lists aircraft it can't place as "position unknown". (Decoder from RF Sentinel, after dump1090.)
- While Siren is open on screen, alerts show as a banner inside the app (with their sound) instead of an Android notification on top.
- Traffic-stop hotspot alerts now only fire at times of day when stops there are common (Settings > Police data > Only at busy times of day; on by default). Places whose data has no times still alert any time.
- Car display: the address works even if the car's keyboard or voice typing capitalizes the code.
- Jacksonville, FL: the Sheriff's Office's recent calls (the last 3 hours) on the map, with the other cities' live calls (Settings > Police data).
- Jacksonville, FL: car break-in, car theft and robbery hotspots, and crash hotspots (the last year), from the Sheriff's Office's daily data.
- Radio diary: Siren keeps a small 3-day record of the dongle (plugged in, unplugged, connected, lost, and a summary every 5 minutes of what it heard), included in problem reports. No places or device IDs.
- Unplugging the dongle now shows "dongle unplugged" instead of retrying every few seconds, and counts as one dropout, not hundreds.

## 2.0.4 · Dec 5, 2026
- Tire sensors: the radio now listens at the tuner's top gain on 315 MHz (stepping down if it overloads), since other cars' sensors are faint; the problem report shows the dongle's data rate, time spent listening, tire gain and strongest burst.
- Fixed: false "radio transmitting nearby" alerts on the same few channels (799.79, 806.79, 813.19, 821.79 MHz...). Channels on the seam between two tuning steps were measured twice, and the partial reading made the whole one look like a transmission every sweep.
- Radio: a channel lit for minutes on end is learned as background, several channels jumping at once by a little is treated as electrical noise, and the alert line can't go below 12 dB (it doesn't affect tire sensors).
- Radio check-up (Settings > Radio): what the radio did this scan, whether it looks healthy, and one-tap fixes for settings.
- Send problem report (Settings > Help & diagnostics): a short report for the developer, with no places, device IDs or network names. Siren offers it when something looks like a bug.
- Ask Siren (Settings > Help & diagnostics): quick questions answered by the on-device AI, which also explains the radio check-up.
- Tire sensors: exact decoders for the common makes (Ford, Toyota, Schrader for GM / Chrysler / Subaru / Nissan / BMW, Hyundai / Kia, Citroen / Peugeot), each message checked by its checksum, with the tire pressure shown. Siren also listens longer each round. (Decoders from RF Sentinel, after rtl_433.)
- Radio hits say "handset" when they have the time-slot rhythm of a handheld or car radio (DMR, P25 Phase 2) rather than a tower, and "closer" or "moving away" as the signal changes.
- New optional band: FirstNet cellular (788-798 MHz), the public-safety LTE network's phone / modem side.
- Watched frequencies can have names ("154.4300 County fire"), and "Never report these ranges" hides a nearby business or utility system.

## 2.0.2 · Dec 4, 2026
- Radio receiver setup guide (Settings > Aircraft, drones & radio > Setup guide): how to connect an RTL-SDR dongle, the antenna length for police radios (8.8 cm arms) and tire sensors (22.6 cm), which way up, where to put it in the car, the settings to use and what to do if something's wrong, with diagrams.
- The startup tour shows the 2.0 screens: the status card, the Nearby switch, the map, a device's details, Air and themes.
- Fixed: two devices with the same kind (an Axon camera and an Axon Signal unit) looked identical; rows now show each device's own name.
- Fixed: the map's alert bar used the long match name, and opening Map from the Air tab kept the Air heading with an empty list.
- Radio receiver: the status card says "Radio: waiting for dongle" and "Radio learning…" until the radio is really running; a replugged dongle goes straight back to watching instead of learning again; on battery and parked it sweeps more lightly and skips tire sensors, saving battery; radio rows show the sensor ID or frequency instead of repeating their name.
- Map: heading-up no longer spins around when you stop; it keeps the direction you were driving.

## 2.0.1 · Dec 1, 2026
- Fixed: opening History at a marked moment landed one row off.
- Fixed: a Bluetooth / Wi-Fi type filter picked on All or in History's filters stayed applied on Matches without showing.
- Fixed: the driving view's "possible police vehicle" line now updates.
- Fixed: phone hotspots with random addresses no longer get a made-up maker name.
- Security: the car display limits how much a connecting device can send, and Search together uses a stronger key from the session code. Search together needs 2.0.1 or newer on every phone in the search.

## 2.0.0 · Dec 1, 2026
- New look. Tabs across the bottom (Nearby, History, Map, Air, Settings), a big status card that reads at a glance (green all quiet, red police nearby, the alert's own colour for others), and simpler device rows: an icon, a plain name and one line with how far and when.
- Themes (Settings > Appearance): Navy, Match wallpaper, Midnight (pure black for night driving), Daylight (readable in sun), High contrast, and Auto day / night by sunrise and sunset. Alert colours stay the same in every theme.
- Driving view: with the phone sideways while scanning (a dash mount), one big status card, the next thing nearby, and big Mute and Map buttons. Switch it off in Settings > Appearance.
- Device details: what it is, how close and what it means first, the actions in one place, and the technical rows (address, signal, history) folded away.
- History: one search box and a Filters button; filters in use show as chips you can tap to remove.
- Settings: 9 sections with icons instead of 15.
- Fewer "Unknown device" rows: hidden Wi-Fi networks are called that, with the maker and model when the network says (most routers, Roku sticks and printers do, even when hidden) or when it can be worked out from the router's address; silent Bluetooth devices are called "Bluetooth LE device". Maker lists updated (140 network makers, 22 Bluetooth companies).
- More devices recognised, from Siren's own logs: crosswalk buttons, Govee lights and sensors, Dreo fans and heaters, myQ garage openers, Square card readers, Escort radar detectors, Vivint security gear, RV controls, Roombas, LE Audio earbuds, smart-home mesh devices and cheap gadgets; GM (OnStar) and Dodge / Jeep / Chrysler (Uconnect) car Wi-Fi, solar traffic signs / speed trailers and device setup networks.

## 1.1.32 · Dec 1, 2026
- Picking your car for "Start scanning when my car connects" (Settings > Scanning) is now a drop-down instead of a long list of every paired Bluetooth device. You can still pick more than one.

## 1.1.31 · Dec 1, 2026
- Fatal crashes, whole US (optional download, Settings > Police call data, about 3 MB): every fatal crash on US public roads from 2020 to 2024, from NHTSA's national records, rural roads included. Places where people died in two or more separate crashes show as crash spots on the map, and while driving Siren warns "Deadly stretch ahead". Works without Police call data turned on.

## 1.1.30 · Dec 1, 2026
- "Start scanning when my car connects" moved to Settings > Scanning (it was under Car display).
- AI summaries now give counts instead of a list: "During this drive you came across 3 pieces of police equipment and 4 other alerts: 2 plate readers and 2 first-responder vehicle devices." Siren does the counting; the AI only words it.

## 1.1.29 · Nov 30, 2026
- First Siren Gemini prototype. On-device AI (Settings > On-device AI, off until you turn it on):
  - Unidentified devices get an AI guess at what they are, marked (AI).
  - History > Ask: type a question like "police stuff yesterday afternoon" and the AI sets the search, time and type filters for you to check.
  - History > Summarize these: a short recap of what the list shows.
  - Summarize each scan when I stop (Settings > On-device AI, off until you turn it on): stop scanning with Siren open and get a recap of that whole scan.
  - What is this? in a device's details: a plain-language explanation, marked as a guess.
  - Suggest a rule when making a watch rule: the AI fills in the name pattern, label and category for you to check.
  - Summarize police activity: near you (Settings > Police call data) or around a place you searched on the map.
  - Second opinion on weak matches (on with the AI): low-confidence routers, printers and talk buttons whose name reads like a shop or home stay listed but don't alert. It never adds an alert, and police or fire / EMS gear nearby overrides it.

## 1.1.28 · Nov 30, 2026
- History search: a search box (names, makers, addresses, what matched), time ranges (last hour, today, yesterday, last 7 days, or a custom from / to date and time) and alert-type chips, to pull up everything from a stretch of time.
- Camera glasses and card skimmers are now separate, each with its own color and its own Sound / Notify switches in Settings > Alerts (they start with your old setting).
- Meta Quest VR headsets are no longer flagged as camera glasses; they're listed as a VR headset.
- The red "Emergency equipment nearby" banner is only for police, fire / EMS, fleet gear and radios. Camera glasses, skimmers and surveillance get their own wording and color (main screen, map and car display).
- Fixed: a network briefly reported without its name could match on its address alone (an Inseego home internet box showed as a vehicle router).

## 1.1.27 · Nov 30, 2026
- Crime hotspots (Settings > Police call data, off until you turn it on): places where car break-ins, car thefts or robberies were reported often in the last 90 days, from the city's own data - New Orleans and Dallas so far - shown in purple on the map. Parked a minute near one, Siren says so ("Car break-ins reported often near here: 12 in the last 90 days, most around 8-10 PM"); robbery spots warn at night, on foot or stopped. Own Sound/Notify switches and its own map filter.

## 1.1.26 · Nov 30, 2026
- Settings remembers where you were in its menu: backing out of a long section (like Alerts, scrolled to the bottom) returns you to the same spot, and each section opens at the top.

## 1.1.25 · Nov 30, 2026
- New-feature dots: after an update, a blue dot shows next to each settings section that got something new (and on the Settings button) until you open it - like a car's settings after an update.

## 1.1.24 · Nov 30, 2026
- Faster detection: Bluetooth now listens at full speed whenever you're driving or Siren is on screen, not only when charging - a patrol car passing at speed is in range for seconds. New: Keep the screen on while charging (Settings > Scanning), so Siren hears everything with the phone on a car charger (some police cameras can't be heard with the screen off). Also: Watch this place's gone devices open their details too.

## 1.1.23 · Nov 30, 2026
- Watch this place: tap any new, back or gone device in its list to open that device's details.

## 1.1.22 · Nov 30, 2026
- Filter the map (Map > Layers > Show on the map): turn off any of devices, plate readers (Flock and others), speed and red-light cameras, traffic-stop and crash hotspots, live police calls, or drones and aircraft - e.g. hide the plate readers to see the hotspots under them. Remembered; alerts aren't affected.

## 1.1.21 · Nov 30, 2026
- Cameras ahead of time (Settings > Storage): download every plate reader, speed and red-light camera within 10-200 km now, so they're on the map and warn you even with no signal; refreshed weekly on Wi-Fi, with progress and storage size shown. Plate readers come from DeFlock's files (no location is sent); speed and red-light cameras from OpenStreetMap, which only learns the area rounded to about 10 km. The classic map now draws only the cameras near the view.

## 1.1.20 · Nov 30, 2026
- Better pinpointing of parked devices: readings are grouped by spot, the device's power is kept to what real radios do, and the circle now shows where it's likely to be (8 in 10). Along one straight road, where the side can't be told, the circle covers both sides instead of guessing one. The pin moves to the estimate only once it's within about 35 m; otherwise it stays where the device was strongest and the circle shows the area.

## 1.1.19 · Nov 30, 2026
- Floating alert bubble (Settings > Alerts, off until you turn it on): a small bubble over other apps like Google Maps or Waze while scanning - green all clear, orange something flagged, red an alert - and a card for a few seconds with what was found, how far and how sure. Drag it anywhere, tap it to open Siren; hidden while Siren is open. Asks for Display over other apps when you turn it on.

## 1.1.18 · Nov 30, 2026
- Drones over Wi-Fi Aware (Settings > Drones & aircraft, off until you turn it on): many newer drones (DJI, most EU models) send Remote ID over Wi-Fi Aware, which ordinary Wi-Fi scanning can't hear; Siren can now listen for it too, on phones that support it. Listen only - nothing is sent.

## 1.1.17 · Nov 30, 2026
- "Keeps turning up": police gear or a tracker heard at 3 or more separate places along your way within 2 hours - even with gaps, when it drops out of range and comes back - now raises "May be following you". Before, it had to stay in range most of the time. A camera you pass twice counts as one place.

## 1.1.16 · Nov 30, 2026
- Start in the car (Settings > Car display): pick your car from the phone's paired Bluetooth devices, and scanning starts when it connects and stops when it disconnects - only if the car started it, so a scan you started yourself keeps going. Optionally records the drive. Off until you turn it on.

## 1.1.15 · Nov 30, 2026
- Quick Settings tile and home-screen widget: start or stop scanning without opening Siren. The widget shows the threat level (red when something is alerting, green all clear), how many devices are nearby and flagged, and a start / stop button. If Siren needs a permission or Bluetooth first, they open Siren to do it.

## 1.1.14 · Nov 30, 2026
- Snooze, like a radar detector's mute: tap the speaker on the main screen to silence every alert for the length set in Settings > Alerts (minutes left show on it); hold it for 5-60 minutes or until you turn it back on. Alert notifications get Snooze all and Mute this (one device, 30 min). Includes 1.1.12 and 1.1.13.

## 1.1.13 · Nov 30, 2026
- Finding a device: a chirp when it is the strongest yet, "you may have passed it" when the signal drops well below its best, beeps that follow the newest reading and stop when it is not heard, and a choice of beeps, vibration or both. Speak alerts (Settings > Alerts): says what was found out loud. Flagged devices show their distance in colour (green far to red very close). New detections: Invoxia GPS trackers, push-to-talk buttons for phone radio apps, FPV drone radios (ExpressLRS). Two phone hotspots sharing a default name are no longer taken for fake Wi-Fi. The export dialog says when to use Safe (e.g. for an AI chatbot).

## 1.1.12 · Nov 30, 2026
- BLE scanning restarts by itself when Bluetooth comes back on (before, it stayed silent until the next half-hour restart or Stop/Start). Inseego's home 5G internet boxes (Wavemaker FX-series) no longer show as vehicle routers.

## 1.1.11 · Nov 30, 2026
- Fewer false matches: a Cradlepoint router now needs a vehicle-looking network name too (Unit 12, Engine 3, its factory vehicle-model name) - routers at Tesla Superchargers, storage units, kiosks and signs stay out of Matches. Known cameras download again when the map-data server is busy (waits up to 90 s and names the app as the server asks). The police aircraft feed backs off while it is down and the log says why.

## 1.1.10 · Nov 29, 2026
- Alerts: every kind of alert now has its own Sound and Notify switch, side by side in Settings > Alerts; with both off it makes no sound and no notification (it still shows in the lists). Flock and other plate readers are one kind, whether Siren hears one nearby or it is on the map ahead - before, a Flock battery heard nearby followed different switches than plate readers on the map. Your old settings carry over, and if any switch that covered Flock was off, Flock starts off.

## 1.1.9 · Nov 27, 2026
- First-time setup: a new install walks through permissions (with why each is needed), which alerts to get, optional downloads, map text size and the extras, with Skip on every page. Then an optional two-minute tour with pictures of the real screens. If you updated, a one-time card offers the tour; it is also in Settings > Help, along with Run setup again. Picking Vector in the map style (Map layers, Settings or setup) before it is downloaded now asks to download it, then switches to it.

## 1.1.8 · Nov 27, 2026
- Fixes from a code and security review: police gear gathered in one spot (an incident, a precinct) is never mistaken for a business and silenced; with the map dragged shut, the red alert banner shows above the list; "Possible police vehicle" no longer repeats every few seconds; a single radio blip no longer counts as a tire sensor; "Forget my car's tire sensors" works while scanning; the built-in dongle driver comes back by itself after a loose cable, stops cleanly, only serves Siren (other apps can't listen to the dongle) and can't be crashed by another app; the vector map stops using GPS when you leave Siren.

## 1.1.7 · Nov 27, 2026
- Map view: the map and list get most of the screen (one slim row on top; filters scroll with the list); a red alert bar on the map (also in full screen) says what was detected and how close, flashing when new, and tapping it goes there; map buttons are round icons - compass rose for north up / heading up, corner brackets for full screen, magnifier, layers, camera, crosshair to follow you.

## 1.1.6 · Nov 27, 2026
- Map and list together: the map on top, the list below, with a handle to drag between them. Tapping a device can show it on the map or open its details (a toggle above the list); tapping a pin scrolls the list to it. On the smaller map, the pin card is one line and the buttons scroll.

## 1.1.5 · Nov 27, 2026
- Fewer false matches: Zebra printers only count when still named with their factory serial (store printers like "WMP04.1766" no longer match); five or more of the same kind of gear in one spot counts as a business and stays out of Matches and alerts; passing AirTags and Tiles only show under Matches once they have been with you.

## 1.1.4 · Nov 27, 2026
- Wi-Fi: after the screen had been off, fast scans (every 8 s) could stay off for 10 minutes or more once you turned it back on; they now come back as soon as Siren is on screen.

## 1.1.3 · Nov 27, 2026
- Radio (RTL-SDR dongle): Siren drives the dongle itself - no separate driver app (Android asks once to allow USB access). New: tire sensors - every car's tires broadcast fixed IDs on 315 MHz, so the same car heard with you for 10+ minutes over 5+ km at several places gives "A car may be following you", even an unmarked car; your own car is learned after two drives. Mark this moment (under the scan status or on the notification) saves the time and place; History opens the log at that moment with what was around outlined. Fixes: a stale first GPS fix no longer counts as miles traveled; clearer radio connection messages.

## 1.1.2 · Nov 27, 2026
- Find its direction (chest sweep), in a live device's details: hold the phone upright against your chest and turn slowly in a circle; your body blocks the signal from behind, so an arrow locks onto the direction it's strongest from and keeps pointing there as you turn. After RF Sentinel's Locate.

## 1.1.1 · Nov 26, 2026
- Vector map: opens at street level where you are (it could open on the whole US, also after switching full screen), Follow me from a zoomed-out view comes in to street level, it follows from the start, and it keeps up with you while driving (it used to trail a second or two behind).

## 1.1.0 · Nov 26, 2026
- Vector map: Follow me now keeps following (it stopped as soon as the map turned), in heading-up, north-up and hand-turned modes; the map draws right away when opened.
- Vector map: pins now show their colors (they were green), and Show all and recorded drives leave room for the buttons and the card at the bottom.

## 1.0.99 · Nov 26, 2026
- Map: Layers button with a choice of map - the new Vector map (sharp street names at any zoom, from OpenFreeMap) or the classic OpenStreetMap map - a history heatmap of where flagged equipment showed up, and recorded drives you can look at again with the flagged equipment along them. The vector map is an optional one-time download of about 4 MB, so the app stays small.

## 1.0.98 · Nov 26, 2026
- New, from ideas in the open-source RF Sentinel app: Watch this place (learns a spot, then shows what is new, gone or back); possible police vehicle when different police gear moves together; devices that switch Bluetooth address are followed as the same device; many more identifiers (Axon/TASER body cam IDs, camera glasses, card skimmers, Motorola radios, e-ticket printers, breath testers, ambulance gear, ShotSpotter, Cellebrite/GrayKey, more Flock and SmartTag IDs).

## 1.0.97 · Nov 26, 2026
- Fixes from a code review: fake Wi-Fi warnings no longer flag neighbours sharing a default name like "linksys", mesh systems and extenders, or Enhanced Open networks; a flagged network stays flagged instead of re-alerting, and Hide on it works. Something that really traveled with you stays in With me after a long stop. A possible crash on the With me tab is fixed. Grouped pins regroup on every zoom. The scanned join screen no longer comes back after rotating. Wi-Fi readings of 0 (no reading) no longer move pins.

## 1.0.96 · Nov 26, 2026
- Search together: the search window shows a QR code; others scan it with their phone camera and Siren opens the join screen with the code filled in.

## 1.0.95 · Nov 26, 2026
- Map: the pin you picked (tapped, or Show on map from the list) is bigger and bright blue, on top of the others; crowded everyday pins are grouped into a bubble with a count (tap to zoom in); Wi-Fi networks without a signal reading no longer show "strongest 0 dBm".

## 1.0.94 · Nov 26, 2026
- Fixed: devices around you showed "With you" while you were parked (for example at a charger): GPS position wobble was counted as miles traveled. Distance now only counts while the GPS says you are moving, and "with you" - plus the police-following and tracker alerts - also needs the device to have been heard at places along the way.

## 1.0.93 · Nov 26, 2026
- Fake Wi-Fi warnings (evil twins): Siren flags a network copying another one's name - an open copy of a password-protected network, a copy of the network you're connected to from different hardware, or Wi-Fi attack gear - with its own notification switch.
- Report camera: a button on the map saves the spot of a camera that isn't mapped; Settings > Cameras lists them with links to add each one to DeFlock or OpenStreetMap.
- Cameras load ahead of you on the highway (about 20 miles), and camera downloads back off properly when the map servers are down instead of retrying every minute.
- Cleaner map and Follow me keeps your zoom.

## 1.0.92 · Nov 26, 2026
- Follow me keeps your zoom: it re-centres the map on you instead of zooming back in.

## 1.0.91 · Nov 26, 2026
- Cleaner map: estimate circles only show for the device you tap, and for matched devices once their location is narrowed down - no more pile of big circles around you on All nearby.

## 1.0.90 · Nov 25, 2026
- Fixed: after the screen had been off, Wi-Fi scanning stayed at every 31 seconds instead of going back to every 8. Scans Android refuses while the screen is off no longer count against fast scanning, and a fast scan is tried as soon as the screen comes on.

## 1.0.89 · Nov 25, 2026
- Updates in the public version: Settings > Backup, sharing & updates > Check for updates asks GitHub for the newest version and opens its release page. Copies installed from F-Droid say to update there instead.

## 1.0.88 · Nov 25, 2026
- Fixed: the Cameras button in the user manual jumped to the top instead of the cameras section, and the Police call data and Search together sections now have buttons too.

## 1.0.87 · Nov 25, 2026
- Settings > Search together has one list of mesh radios: tick the one you are carrying (or a MeshCore and a Meshtastic radio to bridge them). Siren works out which kind each is.

## 1.0.86 · Nov 25, 2026
- Settings > Search together: each radio list only shows its own kind (MeshCore or Meshtastic), and the search card shows the full name of what you are looking for. Meshtastic verified on a T-Echo: Siren connects and sets up its search channel.

## 1.0.85 · Nov 25, 2026
- Search together over Meshtastic: pick your Meshtastic radio in Settings > Search together, and searches reach other Meshtastic searchers miles away. A phone with both a MeshCore and a Meshtastic radio (or a radio and the hotspot) passes messages between them, so mixed teams hear each other.

## 1.0.84 · Nov 24, 2026
- The mesh radio picker in Settings > Search together now only lists mesh radios (MeshCore, Meshtastic and common radio boards), with Show all paired devices for anything else. Search together over MeshCore verified radio to radio between two T-Echos.

## 1.0.83 · Nov 24, 2026
- Search together over MeshCore: pick your paired MeshCore companion radio in Settings > Search together, and searches also reach other searchers miles away without phone signal (updates about every 20 seconds). Siren connects to the radio itself during a search, adds a private "Siren search" channel and removes it afterwards.

## 1.0.82 · Nov 24, 2026
- Search together: several people can look for the same device at once. Tap a device > Search together… to get a code; others tap Join a search on the map. Phones on the same Wi-Fi or hotspot share positions and readings every 2 seconds, encrypted with the code, and every map shows the other searchers and one combined estimate.

## 1.0.81 · Nov 24, 2026
- Seen before: a device's details now list every other time Siren saw it - when, for how long, how strong, and where (Map). Trackers seen 5+ times are now kept in history so they have one too.

## 1.0.79 · Nov 24, 2026
- Suggest a place: Settings > Police call data > Suggest a place to add (and a link on the Search a place card) opens a short form on the project page to ask for a city, county or state to be added.

## 1.0.78 · Nov 24, 2026
- Fixed: classic Bluetooth devices were never listed. Android found them, but its Bluetooth app's results didn't reach Siren; the Bluetooth tab now fills in with discoverable devices (in-car computers, radios and anything in pairing mode).

## 1.0.77 · Nov 24, 2026
- Settings > Storage: choose how much space saved map pictures may use (50-500 MB, 100 MB by default), clear them, and see or clear the downloaded police, crash and aircraft data.

## 1.0.76 · Nov 24, 2026
- Search a place: find any town or address from the map; Siren loads what it has for that area (cameras, police and crash data) and sums it up in a card.

## 1.0.75 · Nov 24, 2026
- Crash hotspots: Utah's crash reports (UDOT) show as orange discs on the map - places with many crashes, with how many and when - plus optional alerts (Settings > Police call data > Crash hotspot alerts). Police call data also shows its source in each alert.

## 1.0.74 · Nov 24, 2026
- Turn the map by hand with two fingers; the orientation button then offers Reset to north.

## 1.0.73 · Nov 24, 2026
- Police call data (Settings > Police call data): near cities that publish their police calls, Siren downloads them automatically. New Orleans: traffic-stop hotspots from the last 3 months (red discs, tap for how many and the usual time), with an alert when you drive toward a busy one. Dallas: live police calls on the map (blue dots). More cities can be added to the list on GitHub without an app update.

## 1.0.72 · Nov 24, 2026
- Readable map text: street names are now drawn at the right size for the screen (they were tiny on sharp phone screens), and Settings > Map > Map text size makes them larger still - up to Largest.
- Map orientation button: switch between Heading up (the map turns with your direction of travel) and North up. Siren remembers your choice.
- Full screen map: the Full screen button shows the map on its own; Exit full screen or Back returns.
- Fixed the map sometimes staying turned after rotating the phone.

## 1.0.70 · Nov 23, 2026
- Fewer false vehicle-router alerts: Cradlepoint routers named after shop and office models (E300, E3000, AER2200, CBA850…) aren't matched any more, and Cradlepoint, Sierra, Peplink and Inseego routers only alert when their name is a vehicle model's (like IBR900) or police or fire / EMS gear is also nearby. A router seen in the same place on an earlier day is treated as fixed and stays quiet. Settings > Alerts > Vehicle routers on their own brings back the old behavior.

## 1.0.69 · Nov 20, 2026
- Fast Wi-Fi scans: with Developer options > Wi-Fi scan throttling turned off, Wi-Fi is now scanned every 8 s. Newer Android versions hide that setting from apps, so Siren used to stay at 31 s; it now tries fast scans itself and drops back to 31 s only if the phone refuses them.

## 1.0.68 · Nov 20, 2026
- Notification switches: Settings > Alerts > Notifications lets you turn notifications on or off for each kind of alert. For example, quiet the Flock, Raven and other surveillance sensors that can be frequent while driving. Alerts you turn off still show in Siren's lists, on the car display and with their sound, if that's on.

## 1.0.66 · Nov 18, 2026
- Speed and red-light cameras: mapped ones from OpenStreetMap show on the map as amber speedometer icons (with the limit, where mapped) and alert you when one is ahead with their own three-note chime. Settings > Plate readers is now Settings > Cameras.
- Aircraft details: download the US aircraft registry (about 8 MB, from the FAA's public records) in Settings > Drones & aircraft to see the make and model, year built, engine, seats, owner and home base of US aircraft in flight details, offline. Delete it there any time.
- Optional online details from hexdb.io (off unless you turn it on) add friendlier type names, the airline flying leased planes, and aircraft from outside the US.

## 1.0.62 · Nov 16, 2026
- Distances read naturally: "within 5 ft" instead of "within 5 ft away" in the banner and alerts.
- Store screenshots added.

## 1.0.61 · Nov 16, 2026
- Flight details no longer look up aircraft type and owner from hexdb.io, so Siren only uses open data services. The aircraft type code from the flight feed still shows.

## 1.0.60 · Nov 16, 2026
First public release.
- Listens for Bluetooth, Bluetooth LE and Wi-Fi signals from police, fire and EMS equipment (body cameras, Axon Signal, radios, light-bar controllers, vehicle routers) and alerts you, with a rough distance.
- Flock and Raven plate readers, plus mapped plate-reader cameras from OpenStreetMap / DeFlock with the direction they face (opt-in, downloads from the internet).
- Unknown trackers that travel with you (AirTag, Tile, SmartTag, Google Find Hub tags), and police equipment that follows you.
- Drones, from their Remote ID broadcasts, and police aircraft from the free adsb.lol feed (opt-in), in the Air tab and on the map.
- Look up and track any flight, with notifications on the days you choose.
- Map, history with CSV export, your own watch rules, hiding your own devices, alert sounds, sharing with your other phones, a page for your car's browser (beta), and radio monitoring with an RTL-SDR dongle (beta).
