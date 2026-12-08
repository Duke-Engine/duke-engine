# Changelog

Versions are `major.minor.patch`. While the major is 0, a minor may break what came before — and
when it does, this page says exactly what to change and how.

## 0.11.0

A host that closes the room on purpose says so: `MultiplayerSession.closeRoom()` sends every guest a `RoomClosed` (a
line `E <player>`, said by the relay alone, from any thread, not echoed) and then closes. A guest's `LockstepGate` goes
to `SessionState.CLOSED` at once and tells `onRoomClosed` once, with no relay to find again (a `RelayFallback` is not
tried) and no silence limit to wait out; it is not `isConnectionLost`. A game that told its guests with an aside line
and let the link's end do the rest (romchi) has the end of the link read as a lost connection, or a silence of up to
twice the limit, whenever the line was lost or came after it. A guest that sends `RoomClosed` is let go, as for any word
not its own. A transport with no peers says nothing (`Transport.closeRoom`, a default). Nothing to change: a game
that wants it calls `closeRoom` where it called `close` to leave, and listens with `onRoomClosed`.

`Duke3D.noStoppedBanner()` turns off the client's "THE GAME STOPPED", drawn over everything, a game that draws its own
screens included, once the game's world has failed (`DukeGame.failure()`). A game that says so its own way (romchi tells
it on its own screen, in its own language) asks for it; the 3D client of any other game says it as before. Nothing to
change.

A guest's wait on a silent host and a host's wait on a silent guest are two limits, set apart. `setSilenceLimit` was one
number for both jobs (the host takes a guest out after it, a guest lets go of a host after twice it), and a game that
wanted a guest to put up with a long hiccup of the host's, over the internet, had to let a silent guest hold the host's
game up as long. `LockstepGate.setPlayerSilenceLimit` / `MultiplayerSession.setPlayerSilenceLimit` is the host's, for a
player it waits on; `setRelaySilenceLimit` is a guest's, for the host it waits on. `setSilenceLimit(L)` is both, at `L`
and `2L`, as before. Nothing to change.

A guest still loading is no longer silent: the progress it says (`LoadProgress`, `DukeGame.loadProgress`) counts, as a
packet does, as its being heard, on the host that takes out a player silent past the limit (`LockstepGate`) and on a
`MultiplayerRelay` that holds no seat. Before, only a command packet did, so a guest that took longer than the limit to
load a match (a slow machine, a big file) was taken out as silent while it loaded and told so as it arrived at the
first frame. Nothing to change.

A game on NVIDIA's Linux driver ends when its window closes. Played half a minute or more, it did not: the JVM was gone
but the process stayed, for ever, in the driver's exit handler (libGLX_nvidia, in pthread_join on a thread already
gone), and once a signal woke it (a `jstack`) it aborted on a double free, exit 134. Romchi on driver 620.73 hung so 10
times in 10 quits after 30 s; the driver's threaded optimizations off, it ended in 0.2 to 0.4 s with 0 five times in
five, with the driver's worker thread gone and its frame times unchanged (cabinet shot at 1920x1080, 6.5 ms either way).
`LwjglWindow` now sets `__GL_THREADED_OPTIMIZATIONS=0` before GLFW loads the driver, on Linux, unless the environment
already names a value. Nothing to change.

GTAO holds a crease's darkness near the screen's edge on screens below 2560x1440 too, and searches as far in the world
at every size. Its hold trusted a history whose kept share was NaN (what a fresh target held, spread over the whole picture
by the bilinear read along the motion, and kept for ever by a mix with a share of 1): on the full-size path not one pixel
was ever held, and a wall's light rose as the far side of its crease turned out of view. Now a history with a NaN in any
channel is not trusted, and a pixel not trusted takes this frame's values outright. And the search's cap, 192 pixels,
is that share of the picture's height at 1800 lines: at 1080 lines 192 pixels reached 1.7 times as far in the world as
at 1800, a crease's halo was 1.7 times as wide on the screen, and a quick turn that took the crease out of view popped.
In romchi's playtest gate at 1920x1080 the lobby's turn.light went from 7.4 to 2.4 (the hold alone: 3.5; the cap alone:
5.3) and the stairs' pops from 2 or 3 to 0 (the hold alone: 3; the cap alone: 0); the lobby's and the stairs' frames,
run alone, took 0.7 ms less (the shorter search). At 3200x1800 the measures and times are within run-to-run noise. On a
screen taller than 1800 lines the search reaches further in pixels than before (230 at 2160 lines, 115 of its own at half
size). Nothing to change.

The irradiance volumes settle in about a second where the player is set down, and to the same light whatever came
before. A probe's light was settled by four captures within 6 m of the eye at 8 captures a frame, behind the town's
thousands still waiting: the light went on moving for seconds after a jump (a playtest's corridor, its light still
rising as the gate turned the eye, turn.light 8.0 when reached first, 3.9 after other places). Now `Duke3D.viewJumped`
gives them up to 150 frames at 32 captures a frame, on the probes within the 6 m alone, while those have not had their
four (a building's inside the game streams in a few frames after the jump is settled in them too); the shown light
follows at 0.2 s in place of 0.5 meanwhile. On a jump home in romchi the picture was within 0.5 of its settled mean luma
68 frames on, where it was still 1.4 off after 240; in the workshop at 3200x1800 by day the burst's 42 frames took
14.1 ms (14.6 at most) against 13.3 to 13.7, at 64 captures a frame they would take 18 to 21. And the captures no longer
take bounce from probes captured under another hour: when the sun or the sky is set at once, every probe of a volume's
captures' atlas is marked so (the third coefficient's alpha), and is left out of the next captures' lookup, as one not
yet captured, till it is captured again; what the picture shows keeps it meanwhile. The playtest tour's places reached
first and after the others were 2.7, 5.1, 2.1 and 13.2 apart in turn-0 mean luma (flat, stairs, lobby, corridor), now
0.3, 0.0, 0.1 and 0.2; the corridor's turn.light 3.9 is 2.4. The stairs' turn.light went from 4.0 to 4.6, over its
4.5: the light there had still been rising through the gate's turn, and that had hidden a fault of GTAO's (next
paragraph). The round of probes already captured keeps a quarter of the budget, on the four volumes the picture reads,
while others wait for their first capture: before, any probe waiting anywhere left it none, and a room near the player
could keep an old hour's light for minutes; those captures take 0.15 to 0.2 ms more of the card's frame in the town
(VolumeLighting, 0.6 to 0.78 ms in romchi's lobby). Nothing to change; a game whose geometry changes at once round the
player (romchi's street, built as its door first opens) queues the volumes there again with `GiVolume.dirty`.

GTAO turns its slices evenly round the view ray, as its integral asks, not evenly on the screen: off the middle of the
picture, directions even on the screen bunched the slices round the ray, and a bare wall lost from 2 to 7% of its sky
as the eye turned it to the edge, light moving with the view where nothing did. In romchi's playtest gate turn.light
went from 4.6 to 0.6 on the stairs, 2.4 to 1.2 in the corridor, 3.8 to 1.4 by the street wall and 2.2 to 1.2 in the
workshop at night; the forest's went from 3.7 to 4.4, on ground beside a tuft of grass that sways in the wind (2.1
with no occlusion at all), whose halo the slices now sample differently. Fading what stands near the end of the search
brought the forest to 3.3 to 3.6 but lightened the rooms' creases by 6 luma, and was left out. The cost is the same.

`Duke3D.windowExactly(width, height)`: a window that size whatever the player last chose, not filling the screen, and
nothing saved: a developer's size from the command line. `window(width, height)` stays the size for somebody who has
never chosen one; on a machine whose player had saved 3200x1800, romchi's `-Dshot.size=1280x720` shots and its playtest
gate had silently run at 3200x1800.

The lit opaque pass shades each pixel about once. `SceneBuffers` already drew the scene's depth before it; now it draws
first what it places exactly as the lit pass does (a material with a `SceneBuffers` technique of its own, PBRLighting's
and a game's, with the depth test on), lays that depth a hair behind (8 steps of a 24-bit depth) into the view's own
buffer, and then draws the rest; the opaque bucket that follows is depth-tested against it, so a surface hidden behind
another is no longer shaded first and painted over. Water and what the plain material draws (a cut-out it fills whole,
a vertex a shader moves) stay out of the laid depth; the lit pass writes its own depth over it, so the effects read the
depth they did. In romchi at 3200x1800 on an RTX 5060 the opaque bucket went from 8.3 to 4.9 ms in the night workshop:
its frame from 17.8 to 14.3 ms (56 to 70 fps), the day workshop's from 15.8 to 13.2, the lobby's from 13.7 to 11.1; the
playtest tour's picture measures stayed within run-to-run noise and its pictures are the same to the eye. A game whose
own `SceneBuffers` technique moves vertices differently from its lit one must make them agree, or what it hides shows
the clear colour.

GTAO looks for the creases at half the width and height on a big screen. Its search reads the depth some forty times a
pixel, up to a few hundred pixels off, and those reads stop hitting the card's cache as the picture grows: in romchi's
workshop on an RTX 5060 it took 9.1 ms of a 24.3 ms frame at 3200x1800, against 1.1 ms at 1600x900. Now its trace and
kept history run at half size there, each of their pixels the nearest of its 2x2 block (a blade of grass a pixel wide
is traced wherever it stands) and the search reading the depth's own pixel under each step, its reach capped and faded
in the screen's pixels as before; the apply pass gathers its 5x5 from them by each pixel's own depth: 1.55 ms. Capped in
the trace's own pixels the reach had doubled and the saw's view came out 2.2 darker in mean luma; now it is within 0.4.
`PictureSettings` has a new component, `occlusionResolution` (`OcclusionResolution.AUTO`, `FULL` or `HALF`;
`withOcclusionResolution`), `AUTO` in `FULL` and every `Quality` step: half where that leaves at least 1280x720 pixels
(2560x1440 and up), every pixel below, where the shaders are the ones they were. With romchi's outline made cheaper too,
its frame at 3200x1800 went from 24.3 to 15.8 ms in the workshop (41 to 63 fps), 23.1 to 13.7 in the lobby and 19.7 to
12.2 on the street; the playtest tour's picture measures stayed within run-to-run noise, but for the forest's turn.light
(2.4 to 4.5): the grass's grain of occlusion that kept a patch of ground out of that measure is gone, and the patch, now
measured, swings 4.7 where it swung 16. To change: a game that builds `PictureSettings` with `new` adds
`OcclusionResolution.AUTO` as the last argument.

Irradiance volumes: the bounce of light that does not depend on where the camera looks. A game gives boxes
(`Duke3D.giVolume(min, max, spacing)`, a handle with `dirty(min, max)` for a moved machine and `remove()`) and may turn on a
clipmap that follows the eye out of doors (`Duke3D.outdoorGi(true)`); a few probes of each are captured every frame, and
`PBRLighting` reads them per pixel for its diffuse indirect light. `PictureSettings` has a new component,
`irradianceVolume` (`withIrradianceVolume`), on in `FULL`, `Quality.HIGH` and `Quality.EPIC`; where it runs it replaces
screen-space GI (`PictureChain` leaves `SsgiFilter` out), and `Quality.HIGH` and `EPIC` no longer have screen-space GI at
all. A GPU that cannot run the volumes keeps the light probes (and `SsgiFilter` where `screenSpaceGi` is on).
To change: a game that builds `PictureSettings` with `new` adds the new `irradianceVolume` argument after
`screenSpaceGi`; a game on `FULL` that gives no volumes and wants the screen-space bounce asks
`withIrradianceVolume(false)`. The rooms of `Duke3D.sunless` are kept sunless in the volumes' capture too.

The irradiance volumes come to the same light however the player got there. Their probes were captured once and then
only by the round, which a volume still filling anywhere starves: light captured under another hour, or before the street
stood, stayed for minutes, and a probe captured while its neighbours were empty kept one bounce where the room has
several. Now the volumes are queued again whenever the sun or the ambient light is set at once (it turns or changes more
in a frame than a day's run does: an hour jumped to, a sleep), and the probes within 6 m of the eye are captured four
times after they are queued, the near ones all once before any again, so their bounce settles. A sunlit flat reached
straight from the start and reached after six other places of a playtest tour was 11.6 apart in mean luma (128.1 and
116.6 out of 255, part of it the old view's history `Duke3D.viewJumped` now cuts), now 1.2. Still short: a stairwell,
whose view reaches past the 6 m, comes up 6 apart by the way it was reached (7 before). The frame's capture budget is the
same; a room is settled in some 4 times the captures it filled in, so its light still moves for a few seconds after a
jump (the tour's turn change up by 0.1 to 0.3 where the hour is set on arrival). Nothing to change.

A game can say the view jumped: `Duke3D.viewJumped()`, called as it sets the eye down elsewhere at once (a teleport, a door
to another place, a cut scene's cut), and `PictureChain.cut(viewPort)` under it. The frame that shows the new view keeps
none of the picture's history of the old one: TAA's, GTAO's kept occlusion and SSGI's sum (which now drops its history on a
TAA cut as GTAO's does), and the scene buffers' motion is worked out as if the camera had stood there. Without it, in a
playtest tour that sets the eye down from place to place, a sunlit flat's walls came up 5 to 10% darker than when it was
the first place, for the whole visit, and its light changed by 6.2 as the eye turned (3.2 with the cut; the lobby's 5.1,
now 2.4). Which history held the old view so long was not pinned down. The irradiance volumes,
the world's light and not the view's, are kept. Nothing to change; nothing is spent on a frame without a jump.

`PictureSettings.withAmbientOcclusion(boolean)`, beside the other switches: GTAO on or off without building the record
with `new`. Nothing to change.

A script can read its block's values and hear what happens to its unit. `ScriptModule.registerScript(factory,
Guard.Data.class, Guard::new)` also takes a `Function<? super Data, ? extends UnitScript>`, so the script is built with
the `Data` its block was read into (`Guard(Data data)`); the `Supplier` form stays, for a script whose `Data` holds
nothing. `UnitScript` has three more hooks, empty by default: `onHurt(DamageType, float amount, ObjectId attacker)`,
`onHealed(float amount)` and `onDied(Death)`. A script that throws in one is disabled, as in `onUpdate`. Nothing to
change; the save format is the same.

Less flicker in a still picture: GTAO looks in four directions a pixel, not two, so the ground round thin things (grass)
no longer crawls with a grain TAA cannot hold, and the sun's contact shadows keep their steps within a pixel over 1080
lines (shorter there, in the world), so thin casters no longer stand in a turning scatter of dots. A lamp's shadow
(`LocalShadowFilter`) takes its share of the light, and whether the surface faces the lamp at all, from the scene's
normals rather than from the depth's: those waver a little each frame as TAA shifts the pixels, and where a lamp was
nearly all the light, whole walls shimmered with it (a held view of a lamp-lit stairwell: a mean change of 1.44 a frame,
now 0.12). Nothing to change.

The light SSGI bounces off a wall fades over a quarter second once the wall turns out of view, rather than going out in
one frame: a ray off the screen brings nothing, and the history's clip put the whole face's bounce out at once (turning
by a stairwell's corner: 9 frames that popped, now none but a corner leaving the picture). Nothing to change.

A crease's ambient occlusion no longer pales as the camera turns it to the screen's edge: GTAO's search stops at the
edge rather than leaving out what lies past it, near the edge it keeps the visibility of the last frames (a new pass,
over the scene buffers' motion) and fades to the new one the less of its search the screen holds, and its cap of 192
pixels is in pixels at the middle of the picture, so a crease is searched as far in the world wherever it is on the
screen (a room's corner turning out of view: its wall's light swung by 20 of 255, now 4). Those last frames are dropped
on `TaaFilter.cut()`, as TAA's own are. While a surface turns toward the edge, and after until its search's share has
settled, the kept visibility is held whole, not only by how much of the search is left: with the irradiance volumes a
room's corner by the window still paled as its far wall left the picture (its wall's light swung by 6 of 255, now 3).
Nothing to change.

The simulation's thread no longer spins a whole core between frames: `GameEngine` parks for all but the last
millisecond of each wait (a capped loop's thread at 4% of a core, was 99%), at the same pace. On macOS it still
spins, as before: a park there woke a 21 ms wait after 60 to 70 ms on the CI's machines (`Jdk.parks()`). Nothing to
change.

A simulation that throws no longer leaves the window on a frozen world in silence: the exception is logged with its
stack, a network match lets go of its peers all the same, `DukeGame.failure()` says what stopped it, and the 3D window
shows "THE GAME STOPPED". A game that draws its own screens may ask `failure()` to say it its own way. A throw while the
game is being stopped is logged, and is no failure.

A host takes from a guest only what a guest says, in its own name — its packets, checksums, progress, chat and
`Resent` — and lets go of a guest that sends anything else (a `PeerLeft`, a `SessionHalted`, another's packet); a relay
found again after the first has gone (`HostTransport.takingResends`) also takes the others' packets a guest held, until
it says `Resent`. A packet for a frame no peer can be near is ignored, and a seat's leaving is told from a frame in
play, so one lying guest can no longer stall every machine until frame 2^31. An order inside a packet
that names another player is left out, alike on every peer. Nothing to change.

A guest given a silence limit (`MultiplayerSession.setSilenceLimit`, until now the host's alone) lets go of a host that
has sent nothing for twice it while a frame waits — hung, asleep, off its network with the connection open — once it has
heard the host step, as if its link had closed: the game is found again through the next in the seats, or ends, rather
than waiting for ever. A host still loading is waited for as long as it takes. Nothing to change; a game that wants it
sets the limit on its guests too — and, through a relay that holds no seat, on the `MultiplayerRelay` as well.

Who has gone silent, and how long to look for a relay found again, are measured on a clock that only goes forward
(`System.nanoTime`), not the wall clock: a machine's clock set back or on in the middle of a game no longer takes out
every player at once, or nobody for an hour. Nothing to change.

A line break in an aside, or in what a game's `PacketCodec` writes, throws `IllegalArgumentException` where it is
sent, rather than ending the link on the other side without a word; a line a reader cannot read is logged as it ends the
link, and an `onAside` listener that throws is logged and no longer ends it. A game whose codec could write a line break
(free text in a command) escapes it.

A socket's line, and a lobby's handshake line, is read no longer than `LineChannel.MAX_LINE` (1 Mi chars): a longer one
ends the channel, so a peer or a stranger can no longer fill a machine's memory with a line that never ends; an aside or
a codec line that long throws where it is sent. A '\r' alone no longer ends a line. Nothing to change while a game's
lines are shorter — a file sent aside in 48 KB pieces is.

`GameEngine.setQuitting` from another thread is always seen by the loop (the flag is volatile). Nothing to change.

On a desktop each game keeps its settings in a file of its own, `~/.duke-engine/<its name>/settings.properties` —
`Duke3D.of` names it by the game's title (`duke-romchi`, `duke-skirmish`) — rather than every game on the engine sharing
`~/.duke-engine/settings.properties` and each other's keys; a game's file is begun once from the shared one, so nobody
loses what he set. The file is written whole or not at all (a temporary file moved over it), so a game killed mid-write
no longer leaves a half file read as defaults. A game that reads a setting before it has a window (`Shell.setting` in
`main`), or whose title can change, names itself first with `Shell.settingsOf("its-name")`; one that does not is known
by its main class. Tests keep their settings in their build folder.

`FirstPersonCamera` stops when the player is not playing (a menu open, the window left): its `velocity()` reads zero
there, and a walk does not carry on for a moment once he is back. Nothing to change.

A window drawing slower than the world steps, or held up for a moment, no longer loses the moments of the frames it did
not draw (a death, a shot, a sound): `DukeGame.takeSnapshot()` is the latest frame with the events of every frame since
the last call, each once, and the 3D window reads through it; a frame drawn again before the world has made another no
longer plays its sounds twice. Up to 256 frames are kept for it (8 s of world, 1 s at rate 8); a window held up
longer loses the oldest, and the log says how many once it reads again. `getSnapshot()` is as it was. Nothing to change; a game that draws its own window and
plays `events()` may read through `takeSnapshot()` too.

One connection that is not a guest no longer ends a lobby: a host lets go of a connection that says something other than
`DUKE-JOIN`, names no port it can use, or is gone at once, and keeps its seat for the next, rather than sending every
seated guest home with an exception. Over channels the game opens (`host(Guests, …)`) and at a relay
(`MultiplayerRelay.admit`) a channel that says nothing for 5 s is let go the same way, and the relay's `close()` no longer
waits on one. Nothing to change.

A banner or a status line set before the match is booted (`DukeGame.setBanner`, `setStatus`) is shown from its first
frame rather than lost. Nothing to change.

A save whose count of ids, places or texts does not fit what follows it is refused by name
(`UnsavedModuleException`), rather than asking for a list of 2^31 or failing with an `IllegalArgumentException`.
`GameSnapshot.load` still resets the world before it reads: after a refusal, load a fresh world, or the one again.
Nothing to change.

A host writes each guest's message for relaying on that guest's reader thread, as it arrives: one that its codec would
write too long or with a line break, or a chat line too long once encoded, lets that guest go there, rather than
throwing on the simulation's thread or sending the others a line their channels end on. A chat line said too long now
throws `IllegalArgumentException` where it is said. Nothing to change.

## 0.10.1

A thread that ever loaded through an asset manager no longer keeps it alive: the per-thread loaders and locators are
kept by the manager now, not in ThreadLocals, so a dropped manager takes its cached models and their buffers with it.
`Lettering` no longer keeps its asset manager in its own cache either. Nothing to change.

## 0.10.0

The renderer is the engine's own: jMonkeyEngine 3.7.0's code now lives here as the `render-*` modules, published as
`uz.duke-engine:render-*`, and nothing draws differently yet. See `render-core/README.md`.

A game can ask for physically based drawing with `Visuals.physicallyBased(true)`: models keep the PBR maps of their
glTF files, lit by a probe of the world's sky, under HDR, ambient occlusion, bloom, tone mapping and anti-aliasing.
Off by default.

The physically based picture has local light shadows, clustered lights, GTAO, SSR, screen-space GI, height fog, water,
TAA, an atmosphere whose sun reddens as it sets, and draws big scenes faster by itself: shared meshes instanced, small
things at fewer triangles, hidden things left out. A game picks `Quality.LOW` to `EPIC`, or writes a `Picture` block in
its `.duke` files. `<game> --shot=<file.png>` takes one picture of the match and quits. What each costs and what is
still missing: `docs/plan/render.md`.

### What to change

- **A game that names `org.jmonkeyengine:jme3-*` itself** switches to the same module under `uz.duke-engine:render-*`
  (`jme3-effects` is `render-effects`, and so on, through the BOM). Packages are still `com.jme3.*`, so no source
  changes; keeping both puts every class on the classpath twice.
- **The RPG library's modules save**: every module of `rpg` is `Saveable` or `@Stateless`, so a save meeting an RPG
  world's things no longer refuses them by name (`docs/save-load-audit.md`, section 3). The ones put on a thing while the
  match runs come back by a reviver: `RpgModules.registerRevivers(factory)` registers those that hold only their figures
  (`AttackBonus`, `AttackSpeed`, `CriticalStrike`, `LevelBonus`, `Summoned`); the ones that also hold something of the
  game's take it from the game: `LootDrop.reviver(table)`, `KeyDrop.reviver(bags)`, `ItemErrand.reviver(bags, rules)` and
  `Mission.Counted.reviver(mission)`, the mission made again by `Mission.restored(...)` and given where it had got to by
  `Mission.save`/`load`. A ground item keeps what it holds whole (`Loot.save`/`read`, `Skill.save`/`read`). Nothing a
  game already calls changes.
- **A hero waits for a way that only bodies shut**: sent for a thing (`PickUp`, `UseItem`, up to the gate) whose way
  his legs find shut by bodies alone, where the ground joins him to it, he stands and looks again once a second until
  `ItemErrand.Rules.stuckFrames` / `stuckFightingFrames` are spent, instead of giving the errand up at once. A way the
  stone shuts still ends it at once. No signature changes.
- **The stronger of two auras of one kind is lent**: a bearer holding two (a `DAMAGE_AURA` of 40 and of 25) lends them
  weakest first, so the stronger is what each in its reach holds whatever the order in its file; one beyond the stronger's
  radius but within the weaker's keeps the weaker. A bearer with one aura of a kind lends as before.
- **Every resource root's `maps.list` is read**: `MapPackages.shipped` merges the lists of all roots that have one, where
  it used to read the first it found. A game whose modules each ship maps now offers all of them; a map listed in two
  roots takes the files of both, read from the first.
- **The game's own camera may be kept out of the walls**: `GameCamera.keepClear(true)` asks the client's scheme to pull
  the eye the game drives in toward what it looks at where standing scenery or the ground is in the way, its gaze kept
  (`ControlScheme.placeClear`, nothing by default); `ActionControls` does it with its shoulder camera's own collision. Off
  again at `release`. A talk filmed close is what it is for; a wide cut scene leaves it off.
- **Scenery that looks real, and a wood that can be drawn**: a piece of scenery keeps its model's cut-out picture (glTF MASK), both
  sides and each vertex's colour as a shade (`FoggedTerrain`: `AlphaDiscard`, `VertexShade`, a `PreShadow` technique).
  `Visuals.instancedScenery(farOf)` draws a painted world's scenery a draw a model a chunk, instances written once, with a far
  mesh past the camera's own chunks; `scenerySunCasts` names what casts the sun's shadow, `sunShadowsReach` how far they are
  drawn. `wideWorldEyes(sight, remembered, forMap)` opens a third-person world further than the shroud's `VisionRange`, for the
  picture alone. `sceneryReadFirst` reads scenery models behind the loading picture. Ground cover's instances are written once too. Nothing changes until asked.
- **The shoulder camera comes back behind the hero**: after a scene or a talk the game directed, and at the start,
  `ActionControls` turns the camera to look the way he faces, not only moves it to him. `BagScreen.onRequest(true)` draws
  the bag's panel only while `toggle()` has it up (and then it holds the keys, so the pointer is free); what is painted
  under it is drawn all the same. Both off or as before for every other game.
- **A game may be played from the hero's shoulder**: `Visuals.shoulderHud(true)` takes the RTS hint of controls off the
  foot, the bar over the hero's own head (the creature the status line's `hero=` names) and, with the RPG part, the hero
  panel's bottom bar and its minimap socket, so the minimap sits in its corner and the game's canvas shows his health. Off
  by default; every other creature keeps its bar. A unit may also keep more of its colour in the shade:
  `UnitVisual.shadeKeeps(share)` (0.55 as always), and the highlight of a model that keeps its maps is almost nothing
  where a texel has no metal in it, so hair and leather no longer shine.
- **A model may keep its maps**: `UnitVisual.keepsMaps(true)` dresses the unit's model with its glTF normal map and a
  highlight made from its metallic-roughness picture (smooth or metal shines, cloth does not), on the client's own sun
  and flat ambient; the client still has no light probe, so nothing is lit as PBR. Emissive pictures are not drawn.
  Off by default: every model is drawn in its colour alone, as before.
- **A scheme may take the right button and read a held control**: `ControlScheme.right(pressed)` (true where it took
  the press, so no order is given by it) and `Context.controlHeld(KeyMap.Control)`; `KeyMap.Control.SPRINT`, a held
  control on no key until the game puts it on one. `ActionControls.rightStrikes(true)` makes the right button strike as
  the left does, and `ActionControls.sprint((game, held) -> ...)` tells the game when the sprint is held or let go.
- **A game may time its own swings**: `WeaponUpdate.blow(victims, share)` strikes one swing now at the victims the game
  chose, each for `share` of the weapon's damage (bonuses and the critical roll counted once for the swing), with no
  wind-up, no reach check and no reload begun, told as fired and landed as any blow is; `Shot.scaled(share)`.
  `ActionControls.strikes((game, heavy) -> taken)` offers each press of the left (light) and right (heavy) button to the
  game before the swing toward the camera's forward; a press it takes sends and holds nothing. All additions.
- **A steered hero busy at a clip is drawn standing**: `MoveUpdate.standsAtWork()`, and the match client no longer
  marks such a unit as walking, so a combo's or a roll's clip is shown while a direction key is held (the walk was
  already held and went on after). Only a steered unit (`Stride`) is affected.
- **`Dodge` is `Saveable`**: a snapshot taken mid-roll keeps the roll.
- **A camera behind the hero's right shoulder**: `ActionControls.shoulder(new ShoulderCamera(...))`. The held mouse
  turns it and tilts it between a pitch under the ground's and one short of overhead; it eases after the hero's first
  unit (and so hides the simulation's steps and a swing's lunge) with no lag on the mouse's turn; and each frame the
  line from the hero to the eye, and one past each corner of the near plane, is run through the map's standing
  scenery (the meshes, so an arched gate is open and a wall of eighty units is a wall; creatures and anything lower
  than `blockerHeight` are passed through) and the ground, and the eye stands short of the first thing — at once on the
  way in, eased on the way out. A screen, a menu or Alt freezes it (the mouse is not held); the game's own camera (a cut
  scene, a talk) still takes the screen, and the camera is back behind him when it gives it up. `ControlScheme.place(
  eye, knock, tpf)` is the hook (called only when the camera is the player's) and `Context.clearRun(from, way, length,
  minHeight)` the ray; both default to nothing. Games that name no shoulder camera are unchanged.
- **`Duke3D.smoothMotion(true)` draws things between the simulation's steps** (`MotionSmoothing`): each on its way from
  where it was drawn to where the last step put it, over the time steps have taken, so a hero is no longer drawn in
  thirty jumps a second beside a smooth camera. A step behind the simulation, a jump over 24 units drawn at once. Off by
  default.
- **`UnitVisual.busyFitted(clip, seconds)`**: a busy clip (`GameObject.busy`) of a creature is played once through in
  that time, for work whose clip has a length of its own. A busy clip nobody fits loops at its own pace, as before.

## 0.9.0

The engine runs on Android. The simulation and the 3D client name no desktop toolkit: the window, fonts, pictures,
settings and held input come from a platform module on the classpath, `client3d-desktop` or `client3d-android`, and a
phone is played with `client3d-touch`. The sections after the list of changes are what was added since 0.8.0.

### What to change

- **A desktop launcher adds `client3d-desktop`** (`uz.duke-engine:client3d-desktop`) to its runtime classpath:
  `ClientPlatform.get()` finds the platform there, and fails at start without one. `client3d`'s `platform` package
  holds the interfaces.
- **A player's colour is a `uz.dukeengine.game.Colour`** (one ARGB int, AWT's packing and its named colours), so the
  API names no desktop toolkit: `addPlayer(name, Colour.RED)`, `getColour(index)`, `GamePlayer.getColour()`. The AWT
  `Color` versions are gone. In `client3d` the colour-taking API takes `Colour` too: `Visuals.UnitVisual.colour/tint`,
  `GhostLook`, `EffectVisual.glow`, `PanelSkin.Piece`, `Duke3D.shadowColour`; `Skin.awtTint()` is gone. From an AWT
  colour: `new Colour(color.getRGB())`.
- **`Lettering(AssetManager, java.awt.Font)` is gone**; `Lettering.of(assets, path)` and `at(pixels)` are as before,
  and `new Lettering(assets, typeface)` takes a `platform.Typeface`. `BitmapFontBaker.bake` takes a `platform.Face` and
  returns the atlas as ARGB pixels (`Baked.argb()`, `width()`, `height()`) in place of PNG bytes; its command line is
  now `uz.dukeengine.client3d.desktop.BakeFont`, the same arguments and the same files.
- **`Duke3D.screenshots(Path folder, String pattern)` is now `screenshots(String folder, String pattern)`**: a game
  passes `path.toString()`.
- **The 2D Swing window is its own module, `game-swing`** (`uz.duke-engine:game-swing`): `DukeGame.start()` is now
  `SwingGame.start(game)`, and `GamePanel`/`GameWindow` keep their package.
- **A game's maps are found through a list**, `maps.list` (`MapPackages.LIST`) beside them, since an APK's assets
  cannot be listed: a build generates it.
- `RtsFlavour.logicOrNull()`: the RTS world, or `null` before a match has made it, for code that asked
  `DukeGame.getLogic()` and checked for `null` — a menu, a front end. `logic()` throws then, as it did, and says so.

### Android

- **`client3d-android`** (`uz.duke-engine:client3d-android`, an AAR, minSdk 35): the platform interfaces on
  android.graphics, the app's files and a dialog, and `DukeActivity`, which a game's launcher extends with its
  `application()`: the screen whole and kept on, the bars hidden, a 24-bit depth buffer, jME's buffers in native
  memory. `uiScale()` is the display's density unless a game lays its screens out by resolution.
- **A content pack downloaded on first launch** (`ContentActivity`, `ContentPack`): a game too big for its APK ships
  its files apart, and the activity mounts them before the client starts.
- **`Duke3D.application()`** starts the client without waiting, for a harness that runs it; `launch()` is start and
  wait, as before.
- **`client3d-touch`** (`uz.duke-engine:client3d-touch`), a `ControlScheme` for a finger: `TouchRts` — tap to select
  and order, a drag to pan, a long press and drag for a box, a pinch to zoom, two fingers to turn, a building placed
  with confirm and cancel — and `TouchHero`, a stick and skill buttons. The HUD and touch sizes scale with the
  screen's density.
- **`-Dduke.stats=N`** logs frame and logic timing every N seconds.
- **A strip (a road) reads its picture's v from the top row**, as the picture is drawn: jME loads pictures flipped, so
  a road had been drawn from the bottom of its picture — the crossings — instead of the straight band at the top.

### More since 0.8.0

- `client3d`: a game's own scene in the world (`Duke3D.scene`, `SceneLayer`), and the player's own eyes in place of the RTS camera — WASD, a held mouse, a cross and what is under it within reach (`Duke3D.firstPerson`, `FirstPersonCamera`).

### A painted world, drawn as Warcraft III, Dota and Generals draw theirs

E16, in parts.

- **A painted map wins over the game's default kit.** A map with paint rows that brings no kit of its own is painted,
  whatever kit the game lays its other maps with; a map's own kit (its look's) still wins over its paint. A game whose
  descent is tiled may paint its open world.
- **Ground pictures are mipmapped and filtered at a slant** (`DukeRtsApp.forTheGround`: trilinear, anisotropy 8, as
  far as the card allows), as a model's skin is, so ground far off under a tilted camera does not shimmer.
- **Painted ground is built a chunk at a time round the camera**, as E10 builds a kit's floor, where the game streams
  its ground (`Visuals.streamGround`): its surfaces, overlays, stone and scenery in chunks of 16 cells a side, the
  nearest first within a frame's budget and the camera's own and the eight round it at once, kept about each chunk's
  corner, culled by the fog a chunk at a time, and let go more than a chunk beyond the reach. Each chunk is, corner for
  corner, what the whole build makes. The fog's per-cell work is only the stone of the chunks built. Measured on a
  900 × 900 painted world of six surfaces: the setup 11 ms where the whole build was 627 ms, the first frame 28 ms,
  then no frame over 4.1 ms walking across it. A game that does not stream its ground builds a painted map whole, as
  before.
- **Blends from the paint alone, Warcraft III style**, where the game asks (`Visuals.paintBlend(PaintBlend)`; null, the
  default, draws each cell its one surface as before). The map's format does not change: its `@Paint` rows and palette
  are all it writes. The rule, `uz.dukeengine.core.map.PaintWeights.at(rows, keys, width, height, cx, cy)`, is the one
  an editor's preview ports, pinned by `PaintWeightsTest`:
  - a corner (`cx`, `cy`), `0 <= cx <= width`, `0 <= cy <= height`, is shared by the up to four cells round it —
    (`cx-1`, `cy-1`), (`cx`, `cy-1`), (`cx-1`, `cy`), (`cx`, `cy`) — those on the map and painted with a character
    the palette names;
  - each surface's weight there is how many of those cells it paints over how many were counted, in the palette's
    order: at most four show, they add up to one, and a corner with none counted shows none;
  - a cell is drawn as its four corners' weights blended across it.

  Drawn a mesh a chunk of 16 cells, each corner carrying the weights of up to eight surfaces — the chunk's, in palette
  order; a chunk where more meet draws the first eight and says so once — in the ground's own shader, each surface's
  picture laid across the world at its coverage, white for a colour and multiplied by it. `PaintBlend` says how the
  borders are drawn: `noise`, a picture whose four channels move each border — only where a surface already shows,
  so none appears where no cell round is painted with it — by `raggedness` (0..1), laid one copy to `noiseCoverage`
  cells; `sharpness`, how narrow a border is (1 a ramp across the cell). `PaintBlend.SMOOTH` is smooth ramps. A map
  that writes its own blends (`@Overlay` and `@Fade`) is drawn from them as before, so a converted Generals map keeps
  its look; a blended map's `@PictureCorners` are not read (cliffs come with part 5).
- **A surface's tint and variation.** `Visuals.surface(paletteValue, new SurfaceLook(tint, variation))` draws the
  surface a palette value names — its picture's path as the map writes it — with its picture multiplied by `tint`
  (`0xRRGGBB`), on blended ground and on ground drawn a surface a cell alike: one picture of grass drawn lush in one
  map and dry in another. On blended ground a large picture (`PaintBlend.variation`, laid one copy to
  `variationCoverage` cells) varies each surface by its `variation` (0..1), each surface reading it a little way off
  the others, so one picture over a valley does not repeat to the eye. `PaintBlend` keeps its four-part constructor,
  which names no variation. Per-cell turning of a picture is not offered: on a picture that runs across cells it draws
  the cells' edges.
- **Cliffs by slope.** `Visuals.paintCliffs(new Cliffs(picture, slope, coverage))` draws a blended map's ground as
  rock wherever it leans past `slope` degrees, the picture laid on the face along its own direction — triplanar, not
  down from above — one copy to `coverage` cells, over a narrow band so a cliff's edge is not a line: a map need not lay
  `@PictureCorners` on its cliffs. On a blended map a `#` cell draws nothing: its stone is its relief. A map drawn a
  surface a cell keeps its stone blocks and its picture corners, as before.
- **Smooth relief.** Blended ground is lit smoothly by default: each corner by the relief round it, with or without
  `Visuals.groundLight`. `Visuals.paintInQuarters(true)` cuts each of its cells two by two — four times the corners,
  each lit by the relief and carrying its share of the blend, so hills are lit more smoothly and borders blended more
  truly — every corner on the relief's own triangles, each quarter cut along the cell's own diagonal: the ground drawn
  is the ground walked. Ground drawn a surface a cell keeps its flat cells, so a Generals map looks as it did. Measured
  blended and streamed on the 900 × 900 world of six surfaces: no frame walking across it over 3.6 ms, 4.3 ms in
  quarters.
- **The move order's arrowheads lie on the slope they are on** (E21): each is spun inward about the vertical as
  before, then tilted onto the ground's normal under it, read from the floor's height a little either side; on level
  ground it is drawn exactly as before. The attack ring, the selection rings and discs were laid over the relief already.
- **Haze and the world picture chosen per map** (E24): `Visuals.haze(from, to, forMap)` and
  `Duke3D.worldPicture(mostTexels, forMap, handed)`, asked of each map's record as it is laid, as E18's streaming is —
  an open world fading at its edge and pictured whole, the floors of a descent neither. The forms without `forMap`
  apply to every map, as before.
- **A world that starts explored** (E38): `Visuals.fogStartsExplored(forMap)`, asked of each map's record as it is laid —
  every cell remembered and none in sight, ground, cliffs and scenery drawn at the remembered light and no creature
  shown, the minimap and the world's picture the same; only the eyes make cells visible. Other maps begin black.
- **Streaming chosen per map** (E18): `Visuals.streamGround(cells, forMap)` builds round the camera only the maps
  `forMap` says, asked of each map's record as it is laid — an open world streamed, the small floors of a descent built
  whole, in one game; `streamGroundFor(map)` is the reach for a map, 0 for one built whole. `streamGround(cells)` streams
  every map, as before.

### The menus in the game's words, at its side

- **`Shell.word(english, said)`** (E29): every fixed word of the pause menu, its questions, the settings screen and the
  front menu's hint, said the game's way, keyed by the English the client says otherwise (`Shell.wordFor`); a word
  not named stays English.
- **Two ways out of a match**, each asked to confirm: `Quit to the main menu` — the game told (`Duke3D.onLeaving`), the
  match let go, the front end shown — and `Quit to the desktop` — the game told, the window closed. They take the place
  of `Abandon the run`, which closed the window. `onLeaving` is now told once a match rather than once a window.
- **`Shell.menuAt(MenuSide, margin)`**: the front and pause menus' rows, and their title, at the left or the right,
  `margin` pixels in from the edge, and only that strip darkened; `MenuSide.MIDDLE`, the default, as ever. A front menu
  over a live `Duke3D.backdrop` is drawn over it, dimmed, rather than on the stone that hid it.

### Sounds the game chooses

- **Music by the game** (E55): `Duke3D.musicByGame(true)` — the client plays no track of its own at a match's start and
  stops none at its menu, and its settings show the music's volume but no track to pick. `HeroBuild.weapon` keeps every
  part of a hero's weapon — its name, targets, clip, scan rate — but its blow.
- **A flat loop, faded** (E56): `Duke3D.loop(cue, fadeIn)` and `stopLoop(cue, fadeOut)`, one a cue on its channel. A
  held `SoundPlayed` let go of fades over `GameSounds.HELD_FADE_SECONDS` (0.3) rather than cutting.
- **The bag heard, footsteps by their ground** (E57): `BagScreen` says `bag_open`, `bag_close`, `item_lift` and
  `item_drop` through the game's bank (`sounding`, `isOpen`); on a painted map a creature walks to
  `walking.<Template>.<surface>`, the surface its cell's picture's file name, falling back to `walking.<Template>`.

### How a blow feels

- **Critical numbers** (E58): `ObjectHurt.critical` (and `Death.critical`, `Shot.critical`), set where a `BlowRoll`
  made the blow harder than 1 — a weapon's shot, a skill's cast, an arrow either looses. `HitNumbers` gains `bigAt`,
  `bigScale`, `bigColour`, `critColour` and `critScale`: a blow he deals of at least `bigAt` (0, none) or a critical
  one is drawn larger in its own colour; heals and blows he takes keep theirs. The old constructors keep working.
- **Hit-stop** (E58): `Visuals.hitStop(new HitStop(seconds, slow, majorOnly, critOnly))` — on a blow that catches, the
  struck and the striker play their animation at `slow` (0 freezes) for `seconds`, the window's alone, never the
  simulation's frames; a second blow within the first's time does not lengthen it. None unless said.
- **Shakes obey `ShakeScale`** (E58): an effect list's `Shake` is multiplied by `Visuals.shakeScale`, as a skill's
  knock already was; 0 moves the camera not at all.
- **A crit's own moment** (E58): a critical blow shows `hurt.<Template>.<type>.crit` where the game names it
  (`Visuals.namesMoment`), else its `.major`. A wave, a line shot (`Arrows.waveAlong`, `looseAlong`, each with a
  trailing `critical`), a charge and a trample tell their hurts critical too.

### The player's settings, and a lighter frame

- **An ambience knob** (E59): `SoundBank.Channel.AMBIENCE`, a channel a Sound block may name, with its own row in the
  settings (`volAmbience`, 70 unless chosen, worded `say("Ambience")`). A loop the game started follows its channel's
  knob as it turns.
- **Camera shake** (E59): a settings row — Full, Half, Off, kept as `shake` — put over the game's `Visuals.shakeScale`.
- **Closest-thing questions sort nothing** (E60): `findClosest` and `findClosestInReach` walk the index's buckets
  in place (`SpatialIndex.eachNear`) rather than copying and sorting them; the nearest, ties to the lowest id, is the
  same answer in any order. A weapon asks whether a module holds its fire without copying its owner's modules
  (`GameObject.anyModule`).

### Where the hero is wanted

- **A mission's leeway** (E61): `Mission.begin(…, leeway)` — the key is laid at the death that leaves no more than
  `leeway` of the counted standing (gone from the world or dead does not stand), where that one fell; never all of
  them, and no second key after. `killed()` stops at `outside()`; 0, and the old `begin`, keep today's rule.
- **The game's marks on the minimap** (E61): `Duke3D.minimapMarks(Supplier<List<MinimapMark>>)`, asked each frame on
  the window's thread — a world point, a colour, a picture or a plain diamond, blinking or not — drawn over the dots,
  and held to the edge on the line from the minimap's middle while off it (`MinimapProjection.markAt`).

### Settings kept, a quiet backdrop, models in their colours, passives framed

- **Settings kept as he leaves** (E62): leaving the settings screen by Escape, or closing the window, keeps and writes
  what he has seen applied (`GameSettings.keep`); Cancel is the one way back.
- **Nothing of play over the backdrop** (E63): the match behind the client's own menu wears no bar, medallion or name,
  as behind a game's front end (`DukeRtsApp.barsHidden`).
- **A model dressed in its base colour** (E64): `skinOf` asks for `BaseColorMap`, `DiffuseMap` and `ColorMap` by name
  before any picture, so a glTF piece with a normal or emissive map is no longer dressed in it.
- **A passive framed on the hero's bar** (E65): `HeroCard.skills` writes `passive` for a learnt skill whose effect is
  passive; `HeroPanel` draws it in a dimmer frame with no key letter, no hover wash and no sweep, and takes no click on
  it (`pressable`) — its card still shows, and its raise badge still takes a point.

### Food and fire

- **Scenery a hero can fell** (E66): `GameLogic.removeScenery(index)` and `restoreScenery(index)`, by a piece's place in
  the map's scenery — its footprint leaves (rejoins) the ground at once, in the checksum, and the picture is told
  (`SceneryChanged`; a world built round the camera builds that chunk again, one built whole its ground).
  `sceneryNear(place, reach)` is the standing piece under a click — a game's `groundOrder` rule answers `Chop` by it,
  and its order carries the place; `getRemovedScenery`/`setRemovedScenery` for a save; `SceneryFootprint.index`.
- **Busy at work** (E67): `GameObject.busy(clip, frames)` — the window loops that clip on it while the frames run and
  it stands (`UnitView.busyClip`, carried as a `busy:<clip>` word); `busy(null, 0)` ends it, and so does a blow that
  does harm. Out of the checksum.
- **A meal's health over time** (E68): the book heals its bearer by the strongest `HEAL` buff it holds, tenths of a
  point a second as a `MANA_AURA` is for mana; `healthPerSecond` counts it, and `BuffScreen` shows it with its seconds
  where the game gave a `HEAL` skill to picture it by (`Words.healthRegen`).
- **A loop at a place** (E68): `Duke3D.loopAt(key, cue, x, y)` and `stopLoopAt(key, fadeOut)` — a campfire's crackle,
  heard as a placed cue is and started again when the listener comes back within its reach.

### A blow that lands with its swing

- **A swing from its wind-up** (E69): `WeaponUpdate.Data.preAttackFrames` — a weapon written in place winds up as a named
  `Weapon`'s `PreAttackFrames` does, before every shot; `WeaponWoundUp` tells the wind-up as it begins, and the client
  starts the attack clip then, not again on the `WeaponFired` it ends in, so the whole wind-up plays and the blow lands
  at its end. A weapon that winds up not at all swings on `WeaponFired` as ever.
- **A blow on the move drawn above the waist** (E70): `Drawn.upperBody()` (`UpperBody = spine`) — an attack or a
  flinch played while the thing moves goes on a composer layer masked to that joint and those below it
  (`UpperBody`), the walk going on in its legs; standing, or naming none, as before.

### A flinch that keeps out of the fight

- **Flinches** (E71): a hurt creature flinches only while it does nothing else — not over a swing, a cast or its
  work, and not while it has a target — and, with `Visuals.flinch(new Flinch(seconds, heavyOnly))`, at most once in
  `seconds`, or only at a critical blow or one of at least `HitNumbers.bigAt`. A creature in a crowd fights rather
  than trembles.

### A stagger in the skill system

- **`SkillEffect.STAGGER`** (E72): a passive — a blow of `Damage` or more after armour, or any critical one, stuns its
  bearer `StunFrames` and keeps him busy at `CastAnim` (his flinch) as long; for `DurationFrames` after, no blow
  staggers him. `DamageListener.onDamage(type, amount, Death, frame)` tells a listener the whole blow, its crit
  among it; the old form is still told, and now has a default.
- **A flinch over a swing** (E72): a busy clip that begins ends an attack or flinch clip under way, its upper-body
  layer too, so a stagger mid-swing is drawn as the stagger.
- **A stagger that holds** (E73): a blow during a stagger no longer ends its flinch — the book holds it to the stun's
  last frame — and a stunned or held mover is drawn standing (`UnitView.moving` false while `DISABLED` or `HELD`),
  its order kept for when it can go on.

### Modern controls: walking by the keys

- **A held direction** (E74): `CombatOrder.MoveAlong(player, units, angle)` — 256ths of a turn, 0 along +x and
  counter-clockwise from above, or `MoveAlong.NONE`; codec line `ALONG`. It replaces the unit's order and walks it
  `speed / 30` a frame along the angle, facing it, no route: a step stopped slides — the whole step, else its x part,
  else its y part — or stands, the order kept. A stun or hold keeps it, a busy clip holds it; `Locomotor.moveAlong`.
- **Held keys to a direction** (E75): `Hotkeys.onDirection(DirectionKeys, changed)` — the client reads the four keys
  each frame (`DirectionKeys.WASD` by default), turns them by the camera onto the ground and tells the game only when
  the direction changes; `NONE` once while a menu, a screen of the game's (`CanvasInput.holdsKeys`) or another window
  has the keys.
- **A camera that follows** (E77): `Visuals.cameraFollow` / `Duke3D.cameraFollow(CameraFollow.of(template))` — the
  point looked at eases after the unit (0.15 s) and 8 ahead of it while it walks (0.4 s); a pan looks away and it eases
  back a second after; `CameraFollow.NONE` is the free camera. A scene the game directs still wins.

### Modern controls: fighting by the mouse

- **An attack toward a point** (E76): `CombatOrder.AttackToward(player, units, point, held)`, codec line `TOWARD` — turned to
  the point, one attack at the weapon's own timing (its wind-up, then the blow, then its reload): a launcher that
  carries to a place looses along the line to the weapon's range (`ProjectileLauncher.launchAt`; the RPG's `Bow` by
  `Arrows.looseAlong`), else the enemy nearest its front within reach and its arc (`WeaponUpdate.Data.swingArcDegrees`,
  120 unless said) is struck as a targeted blow, or nothing is. `held`, again each time it is ready; let go, it ends
  after the swing under way. A `MoveAlong` keeps it (`WeaponUpdate.dropTarget`); any other order ends it.
- **The modern mouse** (E78): `Duke3D.mouseScheme(MouseScheme.MODERN | CLASSIC)`, live — the left button on an enemy
  within `lockReach` (60) of the hero locks on (`AttackObject`), else swings toward the ground held, its point sent
  again as it moves 2 or more, at most every 3 frames, and let go on release; no selecting by the left button. The right
  button orders only where the game names a word or on a thing (`rmbOnGroundWalks` to walk); `quickCast` casts a skill
  at the pointer on its letter. `CLASSIC` is everything as it was.
- **A dodge** (E80): `SkillEffect.DODGE` — `Distance` toward the point over `DurationFrames`, `CastAnim` as long, out of
  harm's way its first `TickFrames` (`ObjectStatus.INVULNERABLE`: no blow takes health or is told, no stun or slow takes
  hold), through creatures and never ending inside one, short of stone, refused over a seal or while held, its own
  weapon's wind-up cut.
- **A game's rows, its keys rebound, the letter on the bar** (E79): `Shell.settingsRow(key, word, choices, fallback,
  chosen)` — a choice of the game's on Settings, kept under its key, read at launch by `Shell.setting(key, fallback)`,
  told at once and told the old choice on Cancel. On the keys page a game's key taken waits for the next key pressed and
  is put on it (`Hotkeys.rebind`, `codeFor`, `actionOn`; a clash changes places), kept as `key.<letter>`; the four
  walking keys too (`walk.keys`). Space is a key a game may bind (`Hotkeys.on(' ', …)`). `HeroCard.skills(…, letterOf)`
  writes a `letter` field; the bar draws a slot's letter and a click on it presses that letter.
- **Ways across** (E81): `TraversalLink(a, b, kind, frames, arcHeight, clip, bothWays, low)`, a map's `Linked`, laid
  by `GameLogic.setTraversalLinks` — a walker whose goal no walk reaches walks to the near end of the link that brings
  it nearest, is carried across in its frames on its arc, busy at its clip, and walks on from the far end; a link one
  way is crossed only from `a`. Routes are planned over a graph of links (`LinkPlanner`): a route crosses as many
  as it needs, one after another, and takes one where it is the shorter way, not only the one way — the walk priced
  by its route, a link by the walker's step over its frames, the ground's zones saying which ends a walk joins
  (`World.joined`).
- **Fewer limits** (E78, E79, E81): a quick cast with no creature under the pointer takes the nearest within 6 of it
  (`DukeRtsApp.QUICK_CAST_REACH`); the client's own controls are rebound on the keys page too, a clash changing places,
  kept as `ctl.<CONTROL>`; a dodge whose line meets a low way across (`TraversalLink.low`) is taken over it.

### A seamless campaign

- **A push out from a point** (E82): `SkillEffect.PUSH` — every enemy within `Radius` of him (or of the point it is cast
  at) is moved `Distance` straight out over `DurationFrames` on an arc `HitWidth` high, short of stone and seals, hurt
  `Damage`, stunned `StunFrames` as it lands, marked with the skill's `Look`.
- **The backdrop kept as the match** (E83): `Duke3D.adoptBackdrop()` makes the match running behind the front end the
  played one, as it stands — no load, its frames going on, its art kept — and `onBackdropAdopted` tells the game on the
  simulation thread, which seats its player with `DukeGame.takeSeat` and starts its story.
- **Regions the story shuts** (E84): `PathGrid.shut(name, cells)` and `open(name)` — no route plans through a shut
  region's cells and nothing walks into them, one already there walking out; a route to one goes as near as it may.
- **A camera path** (E85): `GameCamera.along(keys, frames, ease)` — one move through every `Key`'s point on a
  Catmull-Rom curve, its turn, pitch and zoom eased with it, each key an equal share of the frames.
- **The ground before a world** (E86): built before there is a world — a front end behind a splash — it takes no
  scenery away, rather than failing.

### A hero who fights when told, and rides

- **A weapon that picks nothing by itself** (E87): `WeaponUpdate.acquiresNothing(true)` — idle, it looks for no target;
  an order, a swing toward a point or on the ground, or a skill that aims it works as ever, and it is idle after.
- **A fine grid at a coarse one's cost** (E97): what a body fits at is kept cell by cell for each width and passage, and
  forgotten only round where the ground changed, so a search reads a byte where it scanned the circles round a cell.
  Routes by sectors are laid for each mover's width (`Sectors.of(grid, size, clearance)`): a cell joins a piece only
  where that body fits, so the way across them, and the nearest place it can reach when the goal is shut off, are ones
  it walks rather than ones a body of no width would, and a stretch no longer floods its corridor. Measured on a world
  of 512 map cells walked at two, 120,000 trunks in woods and a shut wall: an order past the wall from 18-50 ms and
  23,554 cells to 4-6 ms and 5,171. Laying a width's sectors costs about 0.4 s there, paid on its first order, or while
  a map loads with `GameLogic.layRoutesFor(radius)`.
  A goal shut off from the body's width alone — a gate narrower than it — is still squeezed to, found by the plain
  sectors, as it was before the sectors knew a width.
  A squeezed route (E102) squeezes through stone by the body's middle, as a walker's step is held only by the cell
  under it, but keeps its whole width off trunks and round still things, which hold its body: a gap between two trunks
  too narrow for it is no way, and it stops at the nearest place it reaches rather than standing wedged in the gap,
  still and moving, for as long as it is ordered there. One standing in a circle already squeezes out by its middle.
- **The interface put away** (E104): `Duke3D.interfaceHidden(() -> inIntro)` — read every frame; while true the engine
  draws none of its own interface (the panel and all in it, the minimap, the bars, hints and order marks), the game's
  own painter still drawn: the interface's view draws the game's canvas alone, and no piece's own showing is touched,
  so a menu hidden meanwhile stays hidden (E105). None, as ever.
- **Places open besides the eyes** (E103): `Visuals.alsoSeen(() -> List.of(new Visuals.Seen(x, y, radius)))` — read each
  frame the fog is worked, each circle opened as a unit's sight opens: in sight while listed, remembered after. Where a
  cutscene's camera looks, a capital always open; none by default. The client's own fog, drawing only.
- **The land before it is walked** (E101): `Visuals.minimapUnseenShows(dim)` — on a painted map the minimap draws a
  cell never seen in its ground's own colour (the surface picture's mean colour, or its palette colour) times `dim`,
  and once seen in it whole; stone as ever, and units and marks hidden where nothing is seen. 0, the dark, as before.
- **A beam's own material** (E99): `Laser`'s new last component `material`, a `.j3md` path — each line drawn with it in
  place of the plain additive one, given `ColorMap`, `Color`, `Time` (the picture's scroll) and `Tiles` where it names
  them, its blend still added; one that will not load draws the plain line and says so once. The thirteen-part
  constructor is kept.
- **Ground cover** (E98): `Duke3D.groundCover(GroundCover)` — what grows on a painted map's ground for the look alone,
  by the palette's picture (`Kind(model, weight, scale, tint)` and a density a cell), grown by the client a chunk at a
  time within `reach` cells of the camera from the map's seed and each cell alone, nothing in a cell the game's `Bare`
  names; each model drawn as one instanced geometry a chunk (jME `InstancedNode`, the model's materials its own), no
  shadows, never in the map, the snapshot, the checksum or the scenery. `atDensity(share)` is the player's off, low or
  high, set by the game's own settings.
  On a fogged map too (E100): `FoggedTerrain.j3md` takes `UseInstancing`, as jME's Lighting does, and a model whose
  material cannot be instanced is drawn as it is rather than ending the window.
  The copies cover makes of a piece's fogged material are kept up with the fog as the client's own are
  (`TerrainScene.onMadeMaterial`): a stale fog window had drawn every piece white.
- **Quicker legs and a mount** (E89): `SpeedModifier` (core), asked by `MoveUpdate` every frame and multiplied into the
  step; the skill book's is the strongest `SkillEffect.MOVE_SPEED` buff and the mount he rides. `SkillEffect.MOUNT` —
  `WindUpFrames` mounting (a step or a blow calls it off), then `BoostPercent` quicker, drawn as `Look`'s template, his
  weapon holding fire, off at a second press, a blow (`EndsOnHurt`) or another cast (`EndsOnCast`, else refused);
  `SkillBook.dismount` for an ordered attack. `Skill.NotIn` — zones a skill is refused in, nothing spent, read from
  `World.zonesAt`, the game's rule (`GameLogic.setZones`). The buff row shows `MOVE_SPEED` (`Words.moveSpeed`).
  A clicked route is quickened too: the share lifts the speed a way is walked and given way at, not only the step.
- **A push that throws a crowd** (E95): `PUSH` throws its victims farthest first, one of its own victims in the way
  flying with the rest — stone, a seal and a body that is no victim still stop it — and each stops short of where one
  thrown before it comes down, so a packed column lands whole, in order, none in another.
- **The hour while the world is drawn** (E86 day/night): `Duke3D.sunlight(Sunlight, seconds)` — the sun and ambient
  lights, the shadows and the painted ground (`AmbientShift`, `SunShift`, `SunDirection` laid over the root) eased to
  it; `hazeColour(rgb, seconds)` the haze and the void behind the world; `lightScale(times)` every light layer's power
  and reach; `worldTint(argb)` a colour over the world alone, in a view of its own under the interface;
  `WeatherLook.rain(argb, stretch)` flakes in a colour, drawn as streaks.
- **A rider on a mount** (E88): `GameObject.rideOn(mount, bone, offset)`, drawing only — the rider's look hung on the
  mount's bone (`UnitView.riding`), the mount drawn where he stands and walking at his speed, the pair clicked and barred
  as the rider. `walking.`, `hurt.` and `died.` are heard by the look drawn where the game named any for it
  (`GameSounds.heardAs`), else by the thing's own template.

### Action, a module of its own, and the engine in smaller pieces (E106)

A walk along a held direction, a swing toward a point and a dodge's roll left `core`, `combat`, `rts` and `rpg` for
a new optional module, **`action`** (`uz.duke-engine:action`, `uz.dukeengine.action`, on `rpg`; in the bom).
`client3d-action` depends on it. A game that never names either has none of it, and a boundary test keeps the main
modules from naming them. What stays behind are seams any game may use: core's `Steering`, combat's `PointAttack`
and rpg's `SkillEffect.MODULE` with `SkillCaster`. What to change for a game that used them:

| Before | Now |
|---|---|
| `CombatOrder.MoveAlong`, its `ALONG` codec line | `ActionOrders.along(player, units, angle)`, a `GameOrder`, and `ActionOrders.NONE` to stop |
| `CombatOrder.AttackToward`, its codec line | `ActionOrders.toward(player, units, point, held)` |
| `RtsLogic` applying the two | the game: `game.onOrder(order -> ActionOrders.apply(order, game.getLogic()))` |
| `Locomotor.moveAlong(angle)`, `MoveUpdate.moveAlong` | `Stride.walk(thing, angle)`, -1 to stop; `MoveUpdate.steerBy(Steering)` beneath it |
| `MoveUpdate.getAlongAngle()` | gone; `isMoving()` says whether it walks |
| `WeaponUpdate.attackToward(point, held)` | `Swing.toward(thing, point, held)`; `WeaponUpdate.attackToward(PointAttack)` beneath it |
| `WeaponUpdate.getToward()` | `getPointAttack()`, null when none |
| `WeaponUpdate.Data`'s `SwingArcDegrees` | gone: a swing strikes in a third of a turn (`Swing`), as the default was |
| `SkillEffect.DODGE` | `Effect = MODULE`, and the hero given the `Dodge` module |

A game's own seam, beside them: a `Steering` the legs follow in place of a route, a `PointAttack` a weapon swings
by, a `SkillCaster` module the skill book asks for a `MODULE` skill after every refusal it would make itself.

The rest of E106 kept every public name: the largest classes are each kept by collaborators of their own, the same
behaviour checked frame for frame — the checksum, a movement trace, a dump of routes and a panel's scene graph the same
before and after. `DukeGame`, `Visuals`, `GameLogic`, `TerrainScene`, `MoveUpdate`, `Pathfinder` and `PathGrid`,
`WeaponUpdate`, `SkillBook`, `HeroPanel`, `LayeredEffects` and `DukeRtsApp`; and Java 25's `getFirst`, unnamed
variables and `Math.clamp` where they read more plainly.

### Action controls

The controls below live in a module of their own, **`client3d-action`** (`uz.dukeengine.client3d.action`), plugged
into the client through its new seam, `ControlScheme` (`Duke3D.controls(scheme)`, `ControlScheme.CLASSIC` the
client's own): a game that never names the module has none of it. What to change for a game that used them:

| Before | Now |
|---|---|
| `Hotkeys.onDirection(keys, changed)` | `new ActionControls().walk(keys, changed)` |
| `Duke3D.mouseScheme(scheme)` | `ActionControls.mouse(scheme)` |
| `Duke3D.cameraFollow(f)`, `Visuals.cameraFollow(f)` | `ActionControls.follow(f)` |
| `Duke3D.captureMouse(true)`, `onMouseMotion` | `ActionControls.holdMouse(true)`; the motion turns an orbiting follow and nudges the aim |
| `Hotkeys.aimBy(AimBy.FORWARD, release)` | `ActionControls.aimAhead(release)` |
| `Hotkeys.onInteract(key, reach, cone, prompt)` | `ActionControls.interact(key, reach, cone, prompt)`, the key bound by the game to `controls.interact(game)` |
| `DukeGame.interactWithin`, `interactTarget`, `interact` | gone; the module looks through `DukeGame.eachSnapshot`, `orderedOwn`, `contextWordOn`, `groundWordAt` and `getOrderedTo` |
| `DirectionKeys`, `CameraFollow`, `MouseScheme` (`uz.dukeengine.client3d`) | the same, in `uz.dukeengine.client3d.action` |

The walking keys' rows on the keys page went with them. What the orders are is the `action` module's (E106,
below). A skill aimed ahead is now cast where it aims (it was cast at the pointer: the aim was read after it was let go).

- **A held mouse** (E90): `Duke3D.captureMouse(true)` — the pointer hidden and the mouse's motion read as how far it
  moved (`onMouseMotion`), the first motion after it is held none; let go while a screen holds the keys, a menu or a
  cutscene is up, `KeyMap.Control.FREE_POINTER` (Alt) is held or another window has the focus.
- **A follow the mouse turns** (E91): `CameraFollow.orbiting(sensitivity, invertX, pitchBand)` — the held mouse's x
  turns the camera round him, its y tilting it within the band (none at 0); `CameraFollow.ORBIT_SENSITIVITY`.
- **Skills aimed ahead** (E92): `Hotkeys.aimBy(AimBy.FORWARD, releaseToCast)` — an aimed key aims from him along the
  camera's forward, at its reach down a lane and two thirds of it at a spot, the held mouse's y nearer and further; a
  creature aim takes the nearest within six of where it points; the left button or the key again casts, the right
  button or Escape gives it up.
- **A strike ahead** (E93): `MouseScheme.ACTION` — the left button swings at the point his reach ahead (a reach of
  `meleeReach` or less), else soft-locks the nearest enemy within `softLockCone` of the forward or shoots straight
  ahead at his full reach; held, sent again as the forward turns; `WeaponUpdate.reach`.
- **Interact on a key** (E94): `Hotkeys.onInteract(key, reach, coneDegrees, prompt)` — the nearest thing a context rule
  names a word for, inside the cone round his facing (the camera's forward while he walks), found with each snapshot
  (`DukeGame.interactTarget`), its prompt drawn over it, and the key giving it what a click on it gives
  (`DukeGame.interact`).
- **Interact with the map's scenery** (E96): the search takes in the standing scenery pieces within its reach and cone
  (`GameLogic.sceneryWithin`), each offered by the ground rule asked at its place (`DukeGame.groundOrder`), the nearest
  of things and pieces alike; the key gives a piece what a click on the ground under it gives (`Interact.unit` -1).

### A route that keeps to the roads

- **`PathGrid.setStepCosts(percentByCell)`** (E52): what a step into each cell costs, as a share of its plain cost — a
  road at 100 and open ground at 200, and a walker keeps to the road where it runs near and leaves it only where it goes
  far out of the way. Every search weighs it, and a route is never straightened across a cell dearer than where the
  straight line starts. Shares of 100 or more keep routes the cheapest; a grid given none routes as ever.

### The story half, a library (E22)

What duke-dungeon built in its own code for its campaign, lifted as E8 lifted the hero: the mechanisms in the
libraries, the words and the story itself the game's.

- **core.map**: `MapZone(name, x, y, width, height, radius)` — a named rectangle or circle in cells, read as a map
  writes it (`MapZone.of`), with `holds`, its middle, its cells and `written()`; a map with named places is
  `Marked` (`zones()`).
- **rpg.story**: `Speaker`, `Conversation` (and its `Line`, an `offer` taken only when accepted), `Npc`, `Quest`
  (`Kind` MAIN or SIDE, `Goal` REACH, KILL, COLLECT, TALK, GIVE, FOLLOW, `Step`, `Done`), `Merchant` and its
  `Ware`; `QuestLog` — the quests going, finished and heard, each goal moved by its own event, its `State` saved
  and restored — reading the game's files through `Lore` (a quest, a conversation, a person by name) and listing the
  tracker's lines as `Tracked`; `Script` and `Trigger` — fired, flags, delays and zones stood in, its `State`
  A greeting called out to a hero walking past is a bark (`QuestLog.bark`, `barked()`): heard, its quests started,
  said over the person's head and not in the box; asked, or an offer, it plays as ever.
  saved. A trigger's `When` and a condition's `Is` are words: the few a story hears itself are `Trigger.When`'s
  and `Trigger.Is`'s, the rest the game's own (`Script.heard(word, …)`, `judgedBy`); its actions are the game's
  own record implementing `Trigger.Action`, read from its files' `Action` blocks by `Binder.vocabulary`.

- **rpg-client-3d**: the screens, each handed the game's words (`Words`, with English `DEFAULTS`), a
  `MenuStyle` look, lookups and suppliers for what it shows, and a callback the game posts its own orders in:
  `DialogueScreen` (the box, its portrait and lines, an offer's question; `Answers`: read, answer, skip — the world
  paused while it is up when played alone), `TradeScreen` (the stock, the bag and the purse; `Open`, `Goods`,
  `Deals`: buy, sell, close), `QuestTracker` (the quests going, MAIN ◆ before SIDE ◇, a step just begun lit, folded
  by `fold()`) and `QuestLogScreen` (going and finished, steps and description, a map button where the game says,
  `click` giving back a `Hit`); and `Cutscene` with its `Shot`s and path `Key`s, as a game's files write them.
- **For an editor**: `@Link` on what names one kind of block — a person's `talk`, a merchant's person and wares, a
  step's `item`, a finished step's conversation, item and next quest, a shot's conversation; a step's `target` names
  the kind its `Goal` says.

What a game coming from its own copies changes:

| Its own | Now |
|---|---|
| `StaticMap.Zone` | `core.map.MapZone` |
| `story.Speaker`, `Conversation`, `Npc`, `Quest`, `Merchant` | the same in `uz.dukeengine.rpg.story` |
| `Tracker.Kind` | `Quest.Kind` |
| `Tracker.Entry`, `Tracker.Step` from the log | `Tracked`, `Tracked.Line` |
| `new QuestLog(story, items, join)` | `new QuestLog(lore, items, join)`, its `Story` a `Lore` |
| `new Script(story)` | `new Script(story.triggers())`; `script.trigger(name)` |
| `Trigger.When`, `Trigger.Is` enums | words (`String`); the game keeps its own beside the library's |
| `Trigger.Action` record | the game's own record, `implements Trigger.Action`, given to `Binder.vocabulary` |
| `QuestLog.Event(When, …)` | `QuestLog.Event(String when, …)` |
| `DialogueScreen(under, input, settings)` | `DialogueScreen(under, input, look, words, conversations, speakers, match, said, inCutscene, hero, answers)` |
| `TradeScreen(settings)` | `TradeScreen(look, words, open, gold, goods, deals)`; its gold floats stay the game's |
| `MissionScreen`'s tracker, `Tracker` | `QuestTracker(entries, frame, words)`; its marks over people and on the minimap stay the game's |
| `QuestLogScreen(settings)` | `QuestLogScreen(look, words, lore, state, onTheMap)`; where a quest is on the map stays the game's |
| `story.Cutscene` | `client3d.rpg.Cutscene` |

### Engine asks, round 23 (duke-generals)

1. **An answer by the target's words and the selection's**: `AnswerTarget` carries the target's `conditions` and
   whether it is a `structure` (the three-part constructor kept), and `Visuals.orderAnswerBy(word, (target,
   selection) -> …)` reads an `AnswerSelection(template, conditions)` of the first selected unit as well — the
   reference's VoiceMoveUpgraded, VoiceGarrison and VoiceSubdue. Asked first; null falls back to the one-argument rule.
2. **An armed button that asks of a thing, or takes a thing or the ground**: `CommandButton.Aim.UNIT_OR_GROUND` — a
   click on a thing presses it with that thing, on open ground with the place and the button's facing.
   `DukeGame.aimThing((button, unit) -> …)`, asked on the simulation thread of the thing under the pointer while a
   thing-aimed button is armed: refused, the pointer is `Deny` and a click sends nothing (`WorldSnapshot.aimFits`,
   a frame behind the pointer as the ghost's colour is). None, every thing taken. `DukeGame.setAim(button, null, …)`
   now means armed for a thing; a null button disarms.
3. **Going into and out of a hold, told**: `ObjectEntered` and `ObjectLeft` (core) — passenger, hold, a `Passage`
   (`BOARDED`, `EJECTED`, `FELL`, `EVACUATED`) and the hold's place — posted by `ContainModule` on a load and on
   every way out (a dying hold letting out is `FELL`; passengers lost with their hold post none). Heard as
   `entered.<hold>` and `left.<hold>`, else `entered` and `left`, and played as the moments of the same names.
4. **Sound modes**: `SoundBank.Voicing`'s `inOrder` — every file of the cue one after another, a loop starting each
   pass at the first (the reference's `Control = all`); an ambient loop by `ambient.<template>.<word>` for each word
   the thing holds, after the deepest hurt word's; and `World.sound(cue, thing|where, hold, pitch)` with
   `SoundPlayed.pitch`, a rate on that play after the cue's own variation (the old forms 1).
5. **A size and a flash the simulation sets**: `GameObject.setDrawnScale(scale)` and `flash(argb, frames)` — drawn
   about its place (its ring with it), the flash's alpha its strength, easing out over the frames; in `UnitView`
   (`scale`, `flash`; the old constructor kept), neither in the checksum nor a save.
6. **Dust by how a thing moves**: `UnitVisual.particlesScaled(conditions, bone, system, ParticleDrive)` — asked each
   draw with its `Motion` (speed, turn, acceleration), answering a size and a rate multiplier (`Scales.OFF` none).
7. **A fall as the game chooses**: `ToppleUpdate.topple(by, from, speed, options)` with `Option.NO_BOUNCE`, and the
   template's `KillWhenStartToppling` (dies at the push, never falls) and `LeftOrRightOnly` (falls to the nearer side
   of its facing) — the reference's `applyTopplingForce`. No `NO_FX`: a topple plays no effect to switch off.
8. **A rebuild**: `RtsSimulation.rebuild(builder, template, place, facing)` — a site at the place whatever stands there,
   at no cost, with no prerequisite, the builder sent to it. Simulation code only: it is no message, so no player can
   send one.
9. **A kept dead thing brought back**: `GameObject.revive(health)` — a thing lying dead (`KeepsDead`) living again, its
   obstacles laid again, `ObjectRevived` posted and `GameLogic.onRevived` told, where a game reopens its bridge's deck;
   false for one living or gone. Die modules that ran are not undone.
10. **A network per hold**: `ContainModule.shareWith(network)` (null, a hold of its own) and `sharedBy()` — passengers
   stay where they were; a game wanting the reference's both-empty rule checks `getPassengerCount()` first.
11. **A closed dock**: `setDockClosed(boolean)` on `SupplyModule` and `SupplyDepot` — the one docked finishes, those
   waiting keep their places, a newcomer is turned away to another pile or depot.
12. **A turn on the spot**: `Locomotor.faceToward(point)` — true while turning at its own rate, in place; a move or a
   stop ends it. Walkers and hovering flyers; a winged flyer cannot (false).
13. **A thing's own relation**: `GameObject.setRelationOverride(player, relation)`, `clearRelationOverride` — read by
   `World.getRelationship(thing, thing)` and `(player, thing)` before the sides' own, by acquiring, keeping a target,
   auras, blasts, crushing and giving way; in the checksum and the save. The reference's
   `TEAM_SET_OVERRIDE_RELATION_TO_TEAM`, for one thing at a time.

### Engine asks, round 22 (duke-generals)

1. **A site kept from a heap**: `PlacementRules.keepClear(template, border, from)` — a site of that template refused
   (`Placement.Fit.TOO_CLOSE_TO_KIND`) within `border` of any thing `from` accepts, outline to outline, after
   `IN_THE_WAY`: the reference's `SupplyBuildBorder`. The ghost and the order ask the same check; rules without it
   change nothing (the eight-part constructor kept).
3. **Ground past the edge, and a sky**: `Visuals.border(cells)` — a ring of that many cells round the map, its edge's
   heights carried outward, drawn in the unexplored colour (the view's own clear colour), never picked or ordered to:
   the reference's border under the shroud (`BorderRing`). `Visuals.skybox(pictures...)` — one cube picture, or west,
   east, north, south, up and down — hung behind everything at the eye (jME's `SkyFactory`), so it never slides with a
   pan; a sky has no height or size of its own here, being drawn at infinity. Neither by default.
2. **The speed the world runs at**: `GameEngine.setLogicRate(multiplier)` — 0.25 to 8, 0 a pause — scales the wall
   time counted toward a step, each step still a thirtieth of the world's second, so frames, checksums and the order of
   orders are what they were; `stepOnce()` runs one frame while paused or at 0. A match of several machines agrees on
   its rate as an order of its own.
7. **A greeting only as a thing was made**: `ObjectCreated(frame, object, how)` — `PRODUCED` by a factory, `UNLOADED`
   from a hold, `RELEASED` as it is handed over; a thing new to the picture with no word of how came `SPAWNED`.
   `Visuals.voicedWhen(how...)` keeps `spawned.<template>` to the ways named (the reference's `VoiceCreate`); a game
   that never asks greets every new thing, as before.
8. **A veteran's shot**: `WeaponFired.rank`, the shooter's experience rank (0 for none; the nine-part constructor
   kept); its moment and sound are looked up as `fired.<weapon>.<rank>` first, falling back to `fired.<weapon>`.
4. **A path of places**: `CombatOrder.MoveTo.append` (`appended()`; on the wire as `,append`, the four-part
   constructor kept) adds the place to the end of each unit's moves — a unit going nowhere goes now — and any other
   order clears them (`RtsSimulation.waypointsOf`, walked by `RtsLogic` in id order). The client sends a ground move
   so while `KeyMap.Control.QUEUE_WAYPOINTS` is held, and a selected unit's queued places are shown as a rally line is
   (`RallyView`, the game's rally look), from where it stands through each.
5. **Silhouettes behind what stands in front**: `Visuals.occlusionMarks(true)`, and `occlusionMarked(view -> …)` for
   things beside the local player's own: each such thing that is no structure drawn once more, after the world and
   before any filter, in its owner's colour at 40% where the depth already there is nearer (`OcclusionMarks`, a
   processor first on the world's view; `Silhouette.j3md`, skinned). One pass with no stencil, so a unit in front, and
   a thing's own parts in front of its others, show it too. Off by default.
6. **An answer by its target**: `Visuals.orderAnswerBy(word, target -> moment)`, `AnswerTarget(template, relation,
   airborne)` — null for a click on the ground; where it gives null the word's own `orderAnswer` answers. Named apart
   so `orderAnswer(word, null)` stays unambiguous; a thing's kinds are not in the picture, so a rule reads its template.
9. **A scene's camera** (`GameCamera`): `fade(colour, from, to, frames)` over the world and under the interface,
   `letterbox(on, frames)` — bars sliding in to 12% of the height each — `lockInput(locked)`, the player's picking,
   selecting, orders, camera keys and wheel kept off (Esc still reaches the menu), and `follow(thing, frames)`, the eye
   closing on a moving thing a share a frame while the game has it, let go by `release` or the thing's death. The client
   reads `GameCamera.screen()` (`Screen`) each frame (`SceneVeil`).
10. **Tracks on the ground**: `Visuals.trackMarks(template, TrackLook(picture, width, lifeFrames, fadeFrames,
   minSpeed, sides[, apart]))` — while such a thing moves faster than `minSpeed` off water, a piece is laid behind each
   side every width it goes, at the ground's height, lying its life and fading over its last frames: the reference's
   `W3DTreadMarks`. A pool of 512 pieces a look, one mesh.
11. **Waves on a shore**: `Visuals.shoreWave(WaveLook(picture, startA, startB, endA, endB, frames, fadeFrames,
   repeatFrames, width))` — its front sliding from the first pair of points to the second at the water's height, its
   body `width` behind, fading at the end and starting again: the reference's `W3DWaterTracks`. Drawn without the
   fog's dark, as the track marks are.
12. **Reloads shared**: `WeaponUpdate.delaySlots(fromSlot, frames)` keeps every other slot from firing for at least
   that long (the reference's `ShareWeaponReloadTime`, done by a module told of a shot), and `reloadFramesOf(slot)`
   says how long a slot waits between shots.
13. **A bone the game drives**: `UnitVisual.driveBone(bone, drive, easeFrames)` — a `BoneDrive` told the thing as
   drawn and its turn rate (`BoneDrive.Input`) gives a `Pose` (a turn about an axis of the model, an offset, shown or
   hidden), eased toward over the game's frames: the reference's `W3DTruckDraw`. A model naming no such bone is drawn
   as the file has it.

### Engine asks, round 21 (duke-generals)

1. **A box picks things where they are drawn**: a drag box tests each thing's drawn middle — its body's bounds, or the
   ground under it with nothing drawn — not a point at height 0 (`DukeRtsApp.drawnCentre`), as a click picks by the body.
2. **The force-attack key**, the reference's `CommandTranslator`:
   - `CombatOrder.AttackGround(player, units, place, forced)` — on the wire as `GROUND` — carried out by
     `WeaponUpdate.attackGround(place)`: the first weapon that may hit ground (`Targets` naming none, or `GROUND`)
     closes to its range and fires on the place, its blast landing there, until a new order lets it go. A launcher may
     carry such a shot (`ProjectileLauncher.launchAt`); one that does not lands it at once.
   - A forced `AttackObject` of a player's own fires on his own or an ally's thing; auto-targeting never does.
   - The client, with the key held: a click on open ground shells it, a click on any thing — his own too — fires on it,
     and the pointers `ForceAttackObj` and `ForceAttackGround` show while something is selected.
3. **Sharper slanted pictures**: `Duke3D.anisotropy(level)` — 1, 2, 4, 8 or 16, the card's most at most, **8 by default**
   — on every texture the world draws, live; `Duke3D.samples(n)` keeps the window's sample count for the next window.
4. **Strips lit as the ground beside them**: each corner of a piece laid along the ground carries the ground's own
   light (`Visuals.GroundLight`) and its material draws by it (`VertexLight`), as the painted ground's corners do.

### A thing's affixes, crits, and its card in colours

- **Affixes** (E43): `Loot`'s new last component `affixes`, each an `Affix(stat, value)` — a `Stat` word, an
  attribute, or the game's own — kept through `joined`, `worth` and every copy. `LootBag.total`, `extra` and
  `attributes` add every acting thing's affixes beside its own figure (`LootBag.affixes(stat)`); in the backpack they
  move nothing. The sixteen-part constructor is kept.
- **Crits, move speed, a worn skill rank** (E44): `Stat.CRIT_CHANCE` and `CRIT_DAMAGE` — a hero's `CriticalStrike`,
  set from what he wears, rolled on the world's random numbers once a blow and once a skill's cast through combat's new
  `BlowRoll`, which the weapon asks once a shot and never to estimate one; `Stat.MOVE_SPEED`, a share of his whole speed
  (`HeroFigures.Found.movePercent`); and `SKILL_RANK:Q`, ranks on that key's skill while worn, for a skill he has
  learnt (`LootBag.skillRanks`).
- **The card in the game's colours** (E45): `BagScreen.colouredBy(lines, nameColour, under)` — coloured
  `BagScreen.Line`s for what a thing gives, its name by rarity, and lines under the hints for the comparison.
- **Digits bindable** — `Hotkeys.on('1', …)` fires: `Hotkeys.codeOf` knows the digits.

### The story's moves, its camera and its cards

- **`ScriptedMove`** (E40, core): a thing moved by the story over so many frames — `along(thing, to, frames, arcHeight)`,
  a slide or a leap, or `fall(thing, to, height, frames)`, from the sky — taking no orders meanwhile and kept from giving
  way (`keepsBusy`), down on the point on its last frame; `onLanded` tells the story on the simulation's thread and
  `ThingLanded` the picture. In the checksum by where it stands.
- **An eased camera** (E41): `GameCamera.moveTo(x, y, frames, Ease)`, `turnTo`, `pitchTo`, `zoomTo` — each with an
  `Ease` (`LINEAR`, `IN`, `OUT`, `IN_OUT`), stepped with the world, all at once; `isMoving` while any is under way. A
  shot that tilts or draws back starts from the player's own view (`DukeGame.setCameraSeen` with pitch and distance).
- **A credits roll** (E49): `DukeGame.creditsRoll(lines, seconds, ended)` — `CreditsRoll.Line` headings and names rising
  up a darkened screen over the seconds, over everything, drawn only; Esc or a click skips it, and `ended` is told on the
  window's thread when it has rolled out or been skipped. `creditsShowing()` until then.
- **A title card** (E42): `DukeGame.titleCard(text, subtext, fadeIn, hold, fadeOut[, takesInput])` — large in the middle
  of a darkened screen, over everything, drawn only; the player's keys and clicks go to nothing while it shows unless
  the game says otherwise. `titleCardShowing()` until the client says it is gone.

### For a game's player screens

- **A list of keys in Settings** (E46): every letter the game claimed or said something of — `Hotkeys.on(key, word,
  action)`, `Hotkeys.describe(key, word)` — with its word, and every control of the client's own on its keys, named
  in English said through `Shell.word`, read as a list that drops open (`Keys`). `Hotkeys.nameOf(code)` names a key.
  Rebinding is not yet.
- **A hero's whole figures in one place** (E47): `HeroProgress.sheetOf(body)` — his `HeroFigures` and
  `HeroRates`: blows a second (`WeaponUpdate.blowsPerSecond`, the same figure every wait is drawn with), health and
  mana a second, and lifesteal — his own, a worn thing's and an aura's (`SkillBook.lifestealPercent`). There is no
  crit in the engine yet to carry.
- **Keys a game's canvas reads** (E48): `Hotkeys.codeOf(char)` public, and `CanvasInput.ESCAPE`, `ENTER`, `SPACE`.

### Coins that bounce and fly home

Three fields of an effect's `Layer` (E39), each drawn in the particles' shader and out of the checksum:

- **`Bounce`**, 0 to 1: the share of its speed a particle keeps on striking the floor under where the effect was
  played — a coin lands and hops; 0, as ever, falls through.
- **`Home = Yes`** with **`HomeDelay`**: played toward a thing — `World.effect(name, where, facing, toward)`,
  `EffectPlayed.toward` — a layer's particles go their own way for `HomeDelay` seconds, then are drawn to the thing
  where it stands as drawn, every frame, and are there as their life ends; the thing gone, they fade where they are.
- **`Flip`**: turns a second across the screen, the picture squeezed by its cosine — a coin turning over.

`EffectLayer.Builder` takes `bounce`, `home`, `homeDelay` and `flip`, as a game's reader of `Layer.fields()` hands
them on.

### A map's scenery: its picture, its tint, and walls in the way

- **`SceneryLine`** (core.map): a map's scenery line read and written by the engine —
  `model[@picture] x y facing scale footprint|WxD [0xRRGGBB]`, in cells. Six words read as they always did, white and
  round.
- **Drawn with another picture** (E34): `MapScenery.picture()`, a path drawn in place of the model's own over every
  material it has — the dark castle of the same pieces. `TileSource.piece(kit, model, tint, picture)`, each picture
  its own master.
- **A tint written into a map** (E35): the line's seventh word, `0xRRGGBB`, read back as it was written.
- **Walls in the way** (E36): `MapScenery.boxLength()` and `boxDepth()` — a footprint written `WxD`, `W` cells along
  its facing from its origin and `D` across, centred, turned as the piece is (90 toward the top of the map). It closes
  the cells whose middles it covers on the layer still things lay, not the map's stone, so no rock is drawn there
  (`GameLogic.setSceneryBoxes`, `SceneryBox`). A round footprint closes no cell, as before.

### Four more shapes of skill

Four effects (E31), each read from the `Skill` fields there were — no new ones:

| Effect | Aim | What it does | Its fields |
|---|---|---|---|
| `WAVE` | ground | a wave down a line that passes through, each enemy within its width hurt once; stopped by stone, a seal or its distance (`Arrows.waveAlong`) | `Damage`, `DamagePerLevel`, `Distance`, `HitWidth`, `ProjectileSpeed`, `Projectile`, `StunFrames` |
| `SKEWER` | open ground | a charge that carries: he drives on at `ProjectileSpeed` a second — at once where it names none — catching every enemy within `Radius` of him as he reaches it, hurt once and held at his front frame by frame, and drops them all there, spread, stunned, when it ends: its distance run, or stone, a seal, his fall or a stun | `Distance`, `Radius`, `ProjectileSpeed`, `Damage`, `DamagePerLevel`, `StunFrames` |
| `DRAGON_BLOOD` | passive | turns aside `BoostPercent` of every blow (`BoostPerLevel` more each rank past the first) on the body's damage scale, and gives back `Heal` health a second each rank | `BoostPercent`, `BoostPerLevel`, `Heal` |
| `PULL` | self | every enemy within `Radius` moved to a point `Range` in front of him, spread, never into stone nor across a seal, hurt and stunned | `Radius`, `Range`, `Damage`, `DamagePerLevel`, `StunFrames` |

A passive's rank is `SkillBook.setRank(key, rank)`, the first where nothing says, and a rank of 0 not held (E32).
What a charge carries never stops it, and is laid ahead of him; a wave, a charge and a pull are marked as a dash is. A charge under way is the book's,
and keeps its bearer busy (`keepsBusy`) until it ends.

### The live scene behind the client's own menus

- **A backdrop behind the stone front menu** (E30): `Duke3D.backdrop` runs and is drawn behind the client's front menu,
  the questions it opens and the settings opened from it — made when it is first shown, torn down when a match starts,
  hosted or joined, made fresh when the front menu comes back — as it always ran behind a game's own front end. Every
  screen over it is drawn dimmed, at the side `Shell.menuAt` says. The menu is about the match it would play, not the
  scene behind it.
- **The menu stays up as the backdrop arrives** (E33): putting the world away for it hid the front menu, leaving
  the scene with no rows over it and no key or click taken; the menu that was up is shown again.
- **`Back`** is said through `Shell.word` too.
- **`Shell.frontRows(List<Option>)`**: rows of the game's own at the top of the front menu — Continue, New game, Load —
  each running its `taken` and opening its question if it has one, as `pauseRows` do on the pause menu.

### Beaten, not killed

- **`BodyModule.setLeastHealth(least)`** (E28): the health no blow takes a body below — the blow that would is cut to
  leave it there, so it never dies of one. 0, as ever, for none.
- **`SkillEffect.UNYIELDING`**, a passive: its bearer's floor is `HealBelowPercent` of his most health, kept as that
  grows, and once a blow has held him there `SkillBook.isBeaten()` says so, from that frame and for good. No
  `ObjectDied`, no kill credit; what being beaten does is the game's.
- **`GrowableBody` honours `setDamageScale`**, as `ActiveBody` always did: what a blow takes now agrees with what its
  `ObjectHurt` says.

### Blows that name their dealer, and a soul drink

- **The rpg's blows say whose they are** (E27): an arrow and its burst, a meteor, and every skill's damage — strike,
  area, dash, burst — land as a weapon's do, with a `Death` naming the shooter or caster and his side, so the
  `ObjectDied` of such a kill names its killer (`killerPlayerIndex` no longer -1). Being whole blows they now post
  `ObjectHurt` and tell the victim's `DamageListener`s too, as a weapon's blows always did.
- **`SkillEffect.SOUL_DRINK`**, a passive a hero may bear: its book counts every enemy its bearer kills
  (`SkillBook.reaped(world, died)`, for the runtime's `onDied`; `getSouls`, `setSouls` for a save), and every
  `TickFrames` souls add `BoostPercent` to `damageMultiplier`, up to `Damage` percent where that is above 0 —
  added to a damage aura, not maxed with it. `BuffScreen` shows it (`+3% Zarba · Jonlar: 37`), its word the new last
  of `BuffScreen.Words`, the five-word constructor kept.
- **A worn thing lends its passives**: `Loot`'s new last component `skills`, and `SkillBook.lendFrom(bag)` — what the
  bag has acting on its bearer lends its passives while it acts, and taken off they are gone; the souls stay with the
  book. `LootBag.acting()` lists what acts. The fifteen-part `Loot` constructor is kept.

| Was | Now |
|---|---|
| `body.damage(amount[, type])` in `ArrowUpdate`, `FallingUpdate`, `SkillBook` | `body.damage(amount, type, new Death(NORMAL, dealer, side))` |
| a game counting souls itself and lending them as a `DAMAGE_AURA` | a `SOUL_DRINK` skill, own or lent by a worn thing; `SkillBook.reaped` from the game's `onDied` |
| `Loot(…, liesAs, slot)` | `Loot(…, liesAs, slot, skills)`; the old constructor lends none |
| `BuffScreen.Words(attack, manaRegen, lifesteal, attackSpeed, seconds)` | kept; `…, seconds, souls)` |
| `BuffScreen.Buff(skill, figure, framesLeft)` | kept; `…, framesLeft, souls)` |

### One hero: his portrait, no drag box, and the pick's own

For a game where only the hero is commanded and what is picked is looked at (E26):

- **The hero's frame is his.** Where the card names a hero (`hero=`), the hero bar's live portrait shows him whatever
  is picked, and with nothing picked; with no hero named, the pick, as before.
- **`Visuals.dragSelects(false)`**: no box is drawn and wherever the button is let go is a click — in place of a drag
  distance of `Float.MAX_VALUE`. True, as before, unless said.
- **`Canvas.drawPortrait(unitId, x0, y0, x1, y1)`**: a creature alive in its portrait — as the game's portrait look for
  its template draws it — in a frame of the game's own canvas, from the next frame on. A part of the window keeps it
  (`HudPart.portraits`, `portraitOf`); the RPG's keeps one, the first the canvas asked for.

### Worn slots and a backpack

A hero's bag may wear things (E25): a slot for each kind of thing worn — the game's words, Qurol, Zirh, Uzuk — and
a backpack beside them that acts on nothing. Only what is worn acts on him; keys, quest items and things to sell are
carried. A bag given no slots is the bag it always was, every slot acting.

| Was | Now |
|---|---|
| `new LootBag(slots, join, topLevel)`, everything acting | the same, unchanged; `new LootBag(wornSlots, backpack, join, topLevel)` for one that wears things |
| a slot index, `0..slots-1` | a place: the backpack's `0..backpack-1`, then the worn slots' in order (`wornPlace(word)`); `at`, `remove`, `DropItem.slot` and `UseItem.slot` take either |
| `Loot(…, use, liesAs)` | `Loot(…, use, liesAs, slot)`, the worn slot it goes in, blank for none; the old constructor is a thing worn in no slot |
| `take` into the first free slot | worn where its slot is empty, and otherwise into the backpack as before |
| — | `shift(place)` puts a backpack thing on, swapping what was worn there back, or takes a worn one off: `Shift` says which, or `NOT_WEARABLE`, `FULL`, `NOTHING`; the order is `ShiftItem(player, place)`, which the game applies as it applies `DropItem` |
| a bag restored by `take`, stand-ins held and taken out | `put(place, item)`, exactly where it was, nothing joined or said; `slots()` reads every place in order to save |
| the figures, of every slot | of what is worn, in a bag that wears things |
| `holds`, `removeAll`, `getFound` over every slot | over every place, worn and carried |
| `BagScreen.Words(items, dropHint, takeHint, useHint, pickUp, toTheGate, use)` | the same, kept; and `…, wornIn, wearHint, offHint)`: the card's `Kiyiladi: Uzuk` and how a thing is put on and taken off |
| `BagScreen`, one grid | for a bag that wears things, its worn slots in a column to the left, an empty one named; a left click on a thing that can be worn sends `ShiftItem` |

### A long list read in linear time

- **A list over many lines** (E23): `DukeText` looked for a list's `]` from the list's start after every line, n² in
  its length — 30,000 one-line scenery items took 50 s. It now goes on from where the last line stopped; the format is
  unchanged.

### A right-click rule beside the others

- **`DukeGame.addContextOrder(rule)`** (E20): a rule asked after the ones already there, the first to name a word
  giving it, so a library's rule and a game's own answer on one match. `BagScreen.show` adds its pickup and gate
  rule this way, so a game adds its own (`Talk`) beside it rather than copying it. `contextOrder(rule)` still sets the
  one rule, putting away any that were added.

### Saving on the way out

- **A game's rows on the pause menu** (E19): `Shell.pauseRows(List<Shell.Option>)`, between Settings and Abandon.
  Taking one runs its `taken` on the client's thread with the simulation paused; one with a `next` question opens
  it — a save's slots — Back and the last answer both coming back to the pause menu.
- **Told before the match is let go** (E19): `Duke3D.onLeaving(Runnable)` runs once on Abandon, on Quit and on the
  window closing, on the client's thread with the simulation paused, so a game may save as it goes. Where there is no
  match, nothing runs.

### A game's own order, applied at once

`GameLogic.applyNow(command)` applies an order in the frame it is given, exactly as one drained at the start of a frame
is: the same checks, the same listeners (`DukeGame.onOrder` for a game's own `GameOrder`), its result in the world before
it returns — for an order the game's own code decides during a frame, a computer player choosing its builder's work, an
order a module queued settled in a tick, as the reference's AI calls its order paths directly. On the simulation thread
only, never from inside a thing's own update; it goes neither to the wire nor into a recording, since every machine runs
the same code. A player's order still goes by `issueCommand` and `DukeGame.postCommand`, on the next frame.

### A thing that hides what is behind it

A template may say `BlocksSight = Yes` — a `blocksSight` component of its record, which `Solid` asks (`Solid.blocksSight`,
false unless it says so). While such a thing stands, the sight cells its footprint overlaps are stone to every
looker's line of sight, exactly as the map's stone is where the game has stone hide the ground
(`GameLogic.setSightHiddenByStone`): the cells themselves seen, what is behind them not, the same for every player.
The cells are laid again at each look, so a thing gone — a gate opened and replaced by its open template — uncovers
them on the next. The 3D client's own fog does the same where its line of sight is on (`Fog.lineOfSight`): the
things standing in each frame's snapshot whose template blocks sight stop it as stone does, an opened gate letting it
through the next frame. `Footprint.cellsOverlapped` is the one rule for which cells a thing covers. Pathing is
untouched. A shut gate, a door, a curtain, a thick hedge.
## 0.8.0

The release after 0.6.0: 0.7.0 is never published, and what its section below lists ships in this one, so a
game coming from 0.6.0 makes the changes both lists of what to change name.

The engine is split so that an RTS and an RPG are two libraries on one layer they share: `combat`, what both fight
with, under `rts` and `rpg`, and the 3D client with each side's part of the window beside it, `rts-client-3d` and
`rpg-client-3d`.

### What to change

- **A new module, `combat`** (`uz.duke-engine:combat`), between `core` and `rts`. `rts` names it as part of its API, so
  a game that depends on `rts`, `game` or `client3d` has it without naming it, and the bom lists it. Twenty-five classes
  moved into it, each keeping its name — an import to change, and nothing else:

  | Was | Is |
  |---|---|
  | `uz.dukeengine.rts.module.` `Weapon`, `WeaponUpdate`, `WeaponSet`, `WeaponSlot`, `WeaponStatus`, `WeaponAim`, `WeaponHold`, `Clip`, `AimOffset`, `TargetRule`, `WeaponBonus`, `DamageModifier`, `RateOfFireModifier`, `Shot`, `ProjectileLauncher`, `StatusUpdate`, `AutoHealUpdate`, `ExperienceModule`, `PursueUpdate`, `Engaging`, `GuardRules`, `Errand` | `uz.dukeengine.combat.module.` the same |
  | `uz.dukeengine.rts.event.` `WeaponFired`, `ShotLanded` | `uz.dukeengine.combat.event.` the same |
  | `uz.dukeengine.rts.message.OrderSource` | `uz.dukeengine.combat.message.OrderSource` |

  A data file names a module by its class's simple name, so no `.duke` file changes, and a save reads as before.
- **Move, attack and stop are the orders every side gives**: `GameMessage.MoveTo`, `AttackObject` and `StopMoving` are
  `uz.dukeengine.combat.message.CombatOrder.MoveTo`, `AttackObject` and `StopMoving` — the same components and
  constructors, and the same lines on the wire (`MOVE,…`, `ATTACK,…`, `STOP,…`), so a recording reads as ever. A
  `switch` over `GameMessage` loses the three cases. An `RtsSimulation` of the game's own is told them by
  `onCombatOrder(CombatOrder)`, no longer by `onRtsCommand`; `CommandCodec.decodeCommand` answers a `Command`, a
  `CombatOrder` or a `GameMessage`, and `encodeCommand` takes either. `DukeGame.postCommand` takes them as it takes
  any command.
- `OrderListener.onOrder` is told a `Command` — a `CombatOrder` or a `GameMessage` — where it was told a `GameMessage`.
- Whether a computer plays a side is core's: `Player.isComputer()` and `setComputer(boolean)`, which `RtsPlayer` has by
  inheriting them, so a call reads as before.
- `RtsModules.MODULES` begins with `CombatModules.MODULES`: the words an RTS's files may use are what they were, and
  the aura's.
- **The views are core's**: the records a frame is shown by moved from `uz.dukeengine.game.view` to
  `uz.dukeengine.core.view`, each keeping its name — `UnitView`, `WorldSnapshot`, `CommandButton`, `CommandPress`,
  `RallyView`, `Turrets`, `MomentWords`, `AimAnswer`, `AimMark`, `BeamView`, `StreamView`, `EffectView`, `CameraView`,
  `FallingWeather` and `ViewRays`. An import to change.
- **A word order is an order every side gives**: `GameMessage.GameOrder` is `uz.dukeengine.combat.message.GameOrder`,
  with the same components and the same `ORDER,…` line on the wire. A `switch` over `GameMessage` loses the case.
  `RtsSimulation.onOrder` and `ordered` are gone: `DukeGame.onOrder` hears word orders as before, and a world run
  without the runtime hands them, with every command of no set it knows, to `GameLogic.onOtherCommands`. An
  `RtsSimulation`'s `onOtherCommand` is core's `GameLogic.onOtherCommand`.
- **The runtime is of no kind**: `game` depends on `combat`, not on `rts`, and runs whatever kind of game it is given.
  `DukeGame.create(title)` runs on the one kind on the classpath — the RTS library's, for a game with `rts` or
  `client3d` among its dependencies, so a game's `create` reads as before; one that depended on `game` alone adds
  `rts` — and `DukeGame.create(title, flavour)` on the one it names. The RTS's own API moved off `DukeGame` onto `uz.dukeengine.rts.RtsFlavour`, which the game makes and
  names or asks for (`game.flavour(RtsFlavour.class)`):

  | Was, on `DukeGame` | Is, on `RtsFlavour` |
  |---|---|
  | `onProduced`, `onConstructed`, `onPlaced`, `onResearched`, `onSold`, `addUpgrades` | the same, chaining on the flavour |
  | `money(player, amount)` | `money(player::getIndex, amount)` |
  | `getBuildOptions(factory)`, `BuildOption` | `getBuildOptions(factory, player)`, `RtsFlavour.BuildOption` |
  | `STARTER_UNITS` | `RtsFlavour.STARTER_UNITS` |
  | `getLogic()`, an `RtsSimulation` | `logic()`; `DukeGame.getLogic()` answers a `GameLogic` |
  | `postCommand(GameMessage)` | gone: `DukeGame.postCommand(Command)` takes it |

  A side of the RTS is `RtsPlayer.of(game.getLogic(), index)`, and the world's armoury `Armoury.of(game.getLogic())`.
  `UnitScript` keeps what any unit does: its `money()`, `productionQueue()`, `trainUnit()` and `setRallyPoint()` are
  gone, and a script on a factory asks its `ProductionUpdate` and its side's `RtsPlayer` itself. The sessions and the
  relay speak the classpath kind's wire, and their factories read as before.
- **A view of a side's sight cells shares their chunks**: `SightCells.View`'s components are `chunks` — each chunk of
  `SightCells.CHUNK` cells a side, null for one nothing has seen — and `everywhere`, where they were `states`. `at(x,
  y)` reads as before, `new View(cellSize, width, height, states)` still builds one from cells given row by row, and
  `states()` gives them back, a copy the size of the map.
- `PathGrid.setLevel` refuses a storey below -32768 or above 32767: a cell's storey is kept in two bytes.
- **A new module, `rpg`** (`uz.duke-engine:rpg`), beside `rts` on `combat`, and in the bom. It is duke-dungeon's RPG
  half (its master at 7eb423d), moved and cut loose from the dungeon's settings. A game that is an RPG depends on it;
  nothing else does, so an RTS — duke-generals, skirmish — builds as before without it. The classes, each keeping its
  name but where the table says:

  | Was, in duke-dungeon | Is |
  |---|---|
  | `uz.dukeengine.dungeon.skill.` `Skill`, `SkillEffect`, `Buff`, `Skills`, `SkillRanks`, `SkillBook`, `CastSkill`, `UpgradeSkill`, `Mending`, `MendingUpdate`, `Summoning`, `Summoned`, `SummoningUpdate`, `SkillTip` | `uz.dukeengine.rpg.skill.` the same |
  | `uz.dukeengine.dungeon.loot.` `Loot`, `LootBag`, `LootTable`, `LootDrop`, `KeyDrop`, `GroundItem`, `ItemErrand`, `ItemUse`, `PickUp`, `DropItem`, `UseItem` | `uz.dukeengine.rpg.item.` the same |
  | `uz.dukeengine.dungeon.loot.` `LootKind`, `LootExtra` | gone: an item's `Kind` and `Extra` are words, `uz.dukeengine.rpg.item.Stat` naming those a hero's figures read |
  | `uz.dukeengine.dungeon.level.` `Levelling`, `Attribute`, `AttributeRules`, `Attributes`, `HeroAttributes`, `HeroBase`, `HeroBuild`, `HeroFigures`, `HeroProgress`, `GrowableBody`, `Recovery`, `AttackSpeed`, `FountainUpdate` | `uz.dukeengine.rpg.hero.` the same |
  | `uz.dukeengine.dungeon.combat.LevelBonus` | `uz.dukeengine.rpg.hero.LevelBonus` |
  | `uz.dukeengine.dungeon.combat.` `Swing`, `ArrowUpdate`, `FallingUpdate`, `Bow`, `EyesOnly` | `uz.dukeengine.rpg.fight.` the same |
  | `uz.dukeengine.dungeon.combat.Shot` | `uz.dukeengine.rpg.fight.Arrows`, beside combat's own `Shot` |
  | `uz.dukeengine.dungeon.run.` `Mission`, `GateUpdate` | `uz.dukeengine.rpg.mission.` the same |
  | `uz.dukeengine.dungeon.run.Seal` | `uz.dukeengine.rpg.Seal`, an interface: the keep's rule stays the game's and answers it |
  | `uz.dukeengine.dungeon.ai.` `SightLine`, `Facing` | `uz.dukeengine.rpg.` the same |

  What the game hands in where the classes read the dungeon's settings or reached into the game:

  | Was | Is |
  |---|---|
  | `new SkillBook(owner, skills, settings, seal)` | `new SkillBook(owner, skills, rules, seal)`, `SkillBook.Rules(muzzleOffset, shotSpeed, summonTurnDegrees, summonTurns, auraPulseFrames, buffLifeFrames, auraMarkLooks, auraMarkTickFrames)` — the `Combat` block's numbers and the heavy shot's speed |
  | `new Bow(owner, data, settings)` | `new Bow(owner, data, new Bow.Defaults(arrowTemplate, arrowSpeed, arrowMuzzleOffset))` |
  | `new EyesOnly(owner, settings)` | `new EyesOnly(owner, settings.storeyHeight())` |
  | `new SummoningUpdate(owner, settings)` | `new SummoningUpdate(owner, (risen, level) -> Spawner.scale(risen, level, settings))` |
  | the dungeon's `Seal` class | a class of the game's implementing `rpg.Seal` — `parts(world, a, b)` as before; `Seal.NONE` parts nothing |
  | `new HeroProgress(gamePlayer, levelling, attributeRules, bannerFrames, bag)` | `new HeroProgress(gamePlayer::getIndex, banner, levelling, …)` — the side asked when wanted, so it may be made before the match binds its players — `banner` saying a word on the hero's own player's screen and `""` taking it off |
  | `playing(HeroLook)`, `getHero()` | `playing(HeroSheet)`: `HeroLook` implements `rpg.hero.HeroSheet` — it has every accessor the sheet asks |
  | `tick(game)`, `carryOver(game, body)` | `tick(game.getLogic())`, `carryOver(game.getLogic(), body)` |
  | the hero's blow as his side's `RtsPlayer.setWeaponDamageBonus` | an `AttackBonus` module on the hero, added when it is first more than 1; his side's bonus is left alone |
  | `new LootTable(catalogue, seed, drop, bossDrop, perDepth)`, `dropFor(objectId, depth, boss)` | `new LootTable(catalogue, drop, bossDrop, perTier)`, `dropFor(world.random(), tier, boss)`; `LootDrop` draws so itself |
  | `Loot`'s `LootKind kind`, `LootExtra extra`, `minDepth` | `String kind`, `String extra` (empty for none), `minTier` — a data file's `MinDepth` line is `MinTier` |
  | a key, `kind() == LootKind.KEY`; `bag.holds(KEY)`, `removeAll(KEY)` | an item whose `Use` is `UNLOCK`, which never joins; `bag.holds(ItemUse.UNLOCK)`, `removeAll(ItemUse.UNLOCK)` |
  | `bag.attackPercent()` and the other totals | as they were, and `total(word)` and `extra(word)` for any word |
  | `Mission.of(world, floor, placed, settings, owner)`, `words(run, step)` | `Mission.begin(world, key, chest, owner, gate, counted, wayIn)`: the game picks the key, the gate, what is counted and the way in; the words are the game's |

  `Skill`'s `Projectile` and `Summons` and `Bow`'s `Projectile` no longer say `@Link`: what they name is a template, and
  a link names one record, which an engine library cannot name for a game. The item modules are in the editor's group
  `Items` (`RpgModuleGroups.ITEMS`) rather than `Economy`.
- **The client is split: `rts-client-3d` and `rpg-client-3d`** (`uz.duke-engine:rts-client-3d`, `:rpg-client-3d`), each
  beside `client3d` on its side's library, and both in the bom. `client3d` no longer depends on `rts`: a game that
  plays an RTS depends on `rts-client-3d` (skirmish does now), one that plays an RPG on `rpg-client-3d`, and a game
  with both sides on both. Each is found by the client on the classpath (`HudPart`, see below); a game names neither
  in code. Moved, each keeping its name:

  | Was | Is |
  |---|---|
  | `uz.dukeengine.client3d.` `HeroPanel`, `HeroPortrait`, `PortraitLook`, `PortraitMood`, `SkillTip`, `StatLook`, `PanelLook`, `PanelBlock`, `PanelPlace`, `PanelAnchor`, `IconLook` | `uz.dukeengine.client3d.rpg.` the same |
  | `Visuals.statLook`, `panelLook`, `iconLook`, `portrait`, `portraits`, `portraitFps` and their getters | the same on `uz.dukeengine.client3d.rpg.HeroLooks`: `HeroLooks.of(visuals).statLook(…)` |
  | `HeroPanel.iconTexture` | `uz.dukeengine.client3d.PanelSkin.texture` |
  | `GameSounds.status`, the card's sounds | the RPG's part, hearing them off the card itself |
  | `uz.dukeengine.rpg.skill.Skills.slots`, `Skills.Words` | `uz.dukeengine.client3d.rpg.HeroCard.skills`, `HeroCard.Words` |
  | `uz.dukeengine.rpg.skill.SkillTip` (the tip's fields), `SkillTip.Words` | written by `HeroCard.skills`; `HeroCard.TipWords` |
  | the client's text build menu and its digit keys, a lone factory's rally point on open ground | the same, from `rts-client-3d` (`RtsHud`); with no RTS part a lone factory takes no click |

  What a game moves out of its own code into `rpg-client-3d`, from duke-dungeon at 7eb423d:

  | Was, in duke-dungeon | Is |
  |---|---|
  | `BagScreen` | `uz.dukeengine.client3d.rpg.BagScreen`: `BagScreen.on(duke, menuStyle, words, gives, buffs)`, `show(game, bag, wire, under)` — its words a `BagScreen.Words` (the items heading, the drop, take and use hints, and the pick-up, to-the-gate and use order words, `PartyOrders`' today), `gives` the game's lines for what a thing gives (its `bonusOf` and `extraOf`, which stay the game's words), `bag` this machine's hero's bag or null, `wire` its `PartyOrders::of`, and `under` its `MissionScreen` |
  | `BuffScreen` | `uz.dukeengine.client3d.rpg.BuffScreen`: `new BuffScreen(settings.skills(), settings.effects(), settings.menu(), settings.panelLook(), hud.buffIcon(), words)`, its words a `BuffScreen.Words` (attack, mana a second, lifesteal, attack speed, seconds); `addsOf(buff)` an instance method |
  | `run/HeroStatus`, the card's fields | written through `uz.dukeengine.client3d.rpg.HeroCard`: `HeroCard.named(name).title(…).rank(…).health(now, most)`… — `experience`, `mana`, `refusedForMana`, `depth`, `headings`, `note`, `stat`, `attribute`, `attributeTip`, `item`, `ordersAreHis`, `order`, `points`, `skills`, `casts` (its `appendCast`) — and `field(name, value)` for the line's other fields (`deep`, `boss`, `hero`, `who`, `look`); what goes on the card stays the game's |
  | `HeroPanel`, drawn by the client | drawn by the RPG's part as before, found on the classpath: nothing to call |
  | `run/Watching` and a hero needing to be selected for his orders | single-hero control (below): his orders go to his hero whatever is picked out. `Watching` stays the game's, for whose card the panel shows |

- **`HudPart`** (`uz.dukeengine.client3d`): a kind of game's part of the window, found on the classpath as a kind of
  game is (a `META-INF/services/uz.dukeengine.client3d.HudPart` line). The client asks its parts what it asked the hero
  panel and the RTS: where a panel stands, the minimap's socket, whether a point is on a panel, whether a key is ready
  and whose the orders are, a key refused or armed, a point to spend, a creature dead, the pause menu's facts, a rally
  point, a build menu — and who the orders go to. Every answer has a default that is the client's own with no part.
- **`Visuals.part(type, whenNone)`**: a kind of game's own looks among the game's `Visuals`, never read by the client's
  own drawing — the hero bar's (`HeroLooks`).
- **`DukeGame.setOrdered(ids)`**: the things the local player's orders go to where they are not the selection, told by
  the window; a click is judged for them — whether an attack would be taken, the word of the order it gives. `null`,
  the default, is the selection.
- `Lettering`, `Shade`, `NineSlice` (and their members the panel uses), `UnitBarReading` and its `read`, two
  `Visuals.UnitVisual` fields (`idleAnim`, `dieAnim`) and `AnimationLibrary.findControl` are public, for the parts.
- `Layer` has a component more, `renews`, after `follows`: a `Layer` made in code rather than read from a block passes
  it, null where it says nothing.

### One seamless world

A world a thousand cells a side and more: what a frame costs follows what is awake and near, not the size of the
world; a route across it costs what its length does; what each side has seen is kept as small as what it walked, by the
simulation, and saved with it; and its ground is built as far as the camera sees. Each part is the game's to take; a
game that takes none plays, routes and draws every frame as before, which every test in the repository holds it to.

- **Things far from every waker sleep** (`Sleep`, `GameLogic.setSleep`, `DukeGame.sleep`): every so many frames, from
  where things stand and in the order they came in, the things farther than the rule's reach from every waker — the
  game's heroes — are put to sleep. A sleeper's modules do not run and it looks at nothing, and all of it stays as it
  was; a blow landing on it wakes it until the rule next decides, a thing marked destroyed leaves the same frame, and one
  that dies of no blow on the rule's next frame. The same frames on every machine.
- **A frame costs what is awake**: the partition's buckets hash apart (a diagonal of them hashed alike, and a busy frame
  went on collisions) and answer in the order things came in, which each thing now carries (`GameObject.getEntered`);
  the world keeps each player's things (`getObjectsOf`, `getOwners`) and what a player is shown is asked of his own and
  his allies' things and of what stands where their reach falls; a side's defeat, its power and an aura look at its own
  or at what is near (`World.thingsNear`); a thing marked destroyed is reaped from the list of those marked; and the
  ground under the still things is laid again only when one of them changed what it lays, cell for cell as a ground
  laid whole. Five thousand monsters asleep on a 900-cell world cost 0.06 ms a frame where awake they cost 5.
- **Routes by sectors** (`Sectored`, `GameLogic.setRouteSectors`): a map that says so is kept in sectors of so many of
  its cells a side, each sector's open cells in the pieces a step joins inside it (`Sectors`), joined to their
  neighbours'. What reaches what is answered by them — the same cells together as the zones worked out whole
  (`Zones.over`), kept sector by sector as the ground changes, the grid now recording where it changed
  (`PathGrid.changesSince`). A route is found through the pieces its way crosses and then cell by cell a stretch of two
  sectors at a time, by the search's own steps, costs and turns: corner to corner of a 1024-cell world examines some
  nine thousand cells in about 15 ms, where the whole grid's search examined nearly half a million in 800; of a
  4096-cell one, about a hundred thousand in 90 ms. A search's arrays on a map past two million cells hold only the
  cells it touched, with the same answers.
- **What each side has seen, kept small and by the simulation**: sight cells in chunks made as a side's lookers first
  cover them, the cells in sight kept with the frame each was last covered — every answer the one the cells kept whole
  gave. A view a client is shown shares the chunks, so the client's discovery takes again only the chunks that changed.
  Where the game says so (`GameLogic.setSightHiddenByStone`) stone stops a line of sight and a floor above a looker's is
  seen with nothing on it in sight — a crawler's dark kept by the simulation, the same on every machine. What a side
  has seen is remembered and recalled (`getSightMemory`, `setSightMemory`) and saved with a game (`GameSnapshot`'s
  `SIGHT` lines).
- **The fog's and the minimap's pictures** send only the tiles of 64 texels that changed to the card
  (`Renderer.modifyTexture`), the whole picture where most of it did.
- **The ground streamed** (`Visuals.streamGround`): a kit's floor built a chunk of 16 cells at a time within so many
  cells of where the camera looks, and chunks further off let go — each chunk corner for corner what the whole build
  makes, its geometry kept about its own corner. A chunk is built a step at a time — its plan, a batch of its pieces,
  its scenery, one material's merge — for as long as a frame's budget allows, the nearest first, so ground coming into
  reach is built before it is seen; the camera's own chunk and the eight round it at once, so what is under the camera
  is never missing. A world whose cells wear looks of their own asks each cell's look as its chunk is built, never the
  whole world's at once. A painted map is built whole, as before.
- **The dark kept round the camera**: on a world built round the camera, what the player has seen and sees stays two
  bits a cell for the whole world, but how brightly each cell is drawn is kept only for a window round where the camera
  looks, which follows it, and the fog's picture is the picture of that window, laid over the ground a copy after a
  copy — a place of the ground always its own texel, only the ground coming into the window drawn as it moves, past it
  drawn never seen. The fog is as sharp as the game's texels a cell (`Fog.texelsPerCell`) whatever the world's size.
  What changed is counted where it was written, where the whole map was compared with itself every frame; over the
  whole map every answer is the one the discovery kept whole gave.
- **The minimap round the hero** (`Visuals.minimapSpan`): the cells round where the camera looks, its picture sliding
  under it, the things and the view's outline on it where they stand and a click on it where it points; a map no wider
  than the span, and a game that names none, the whole map as always.
- **The whole world as a picture** (`Duke3D.worldPicture`), for the game to draw on its canvas where it likes — a map
  screen, a scroll: at most as many texels a side as it asks, each the most seen of its cells in the minimap's colours,
  kept from what changed and handed again for each new world.
- **A haze** (`Visuals.haze`): the ground fades into nothing — the fog's own colour, the window's background — from so
  many cells round where the camera looks to so many more, so the edge of the ground built round the camera is never
  seen; round where the camera looks, not the eye, so zooming out fades nothing near the hero.
- A unit some forty-one thousand units from the origin walks as one beside it, step for step: a float there is a 256th
  of a unit.
- The water takes the size of a new world's fog picture with the ground: made before the picture took it, it read its
  dark from the picture's edge on a world's first build.

Measured on this repository's machine, without a card, the client's own work — the dark, its picture, the minimap and
the ground built round a hero walking 2.4 cells a second: a frame 0.5 ms on a world 1024 cells a side and 0.5 ms on one
of 4096; its first frame under 0.1 s on either, where the pictures kept whole took 1.8 s on the wider; the dark and the
minimap laid at load 0.1 s on the wider. A frame's worst there was 12 to 21 ms, most of it the collector of a test's
small heap; a chunk's largest step is one material's merge, about a millisecond for four hundred pieces once warm.

**Where the next limit lies**, and what lifting it would take:

- **Cells in memory.** The grid keeps every cell in flat arrays — some eleven bytes a cell, and more where movers,
  zones and scenery are — so a world of 4096 cells a side holds a few hundred megabytes of them, and a cell's index
  runs out at 46,000 a side. Past that the grid must be kept in chunks and paged from disk by where the awake things
  and the routes need them; its seams — the change log the sectors keep up with, sight kept in chunks, the ground built
  a chunk at a time — are the ones that paging would use.
- **Laying a world.** A world is handed over whole, and its cells are read once when it is laid: the sectors of a world
  4096 cells a side take about 1.6 s to build, and each pass the client makes over the map's cells at load about 0.1 s.
  A world generated as it is walked would lay chunks ahead of the hero into a grid kept in chunks; the sectors are
  already kept current as cells change after load (`PathGrid.changesSince`).
- **Positions past about 100,000 units.** Positions are floats: at 131,072 a float is a 64th of a unit, and a step
  there moves by that much. Past it the simulation needs an origin that moves — every position shifted by whole cells
  at fixed frames, the same on every machine — or positions of more bits; the client already keeps the ground about
  its chunks' corners, and would draw everything about an origin near the camera.
- **Routes wider still.** Corner to corner of 4096 cells is about 90 ms, most of it the search over pieces; a world
  four times as wide wants sectors of sectors.
- **Who sleeps.** Deciding costs a look at every thing's cell every so many frames — nothing between — which is cheap
  for thousands and not for hundreds of thousands; the partition could be asked for what stands round each waker instead.

Not measured here: frames a second on a graphics card, which this repository's machine has none of.

### A runtime of no kind

The runtime — `DukeGame`, its sessions, replays, snapshots and scripts — runs a kind of game it does not know, which
brings what only it knows through core's `Flavour`: its world (`newWorld`), the records its blocks are read into
(`templates`), its wire and what the wire carries (`codec`, `carries`), its own setup once its players are in
(`began`), and its parts of the picture (`ViewParts`: whether a thing is a structure and may be picked, what it has
queued and carries, how far it is built, its turrets and rally point, a side's money and spare power). A library offers
its kind as a service, and `Flavour.found` is the one on the classpath. What the runtime does each frame on the
simulation thread — work and orders posted from other threads, the game's per-frame code, the annihilation rule — runs
where the world's `simulate` is, just before it (`GameLogic.eachFrame`), in the same order as before; commands of no
set the world knows reach the runtime by `GameLogic.onOtherCommands`. A match's art is planned from the modules whose
data names what their thing may bring into the world (`Brings`), a factory's build list among them.

### The RTS, a flavour

`RtsFlavour` is the RTS as a kind of game: `RtsLogic` — the RTS world with the standard orders applied, moved into
`rts` — `RtsTemplate`, `CommandCodec`, the RTS's view parts, and the RTS's own API beside the runtime's: what a factory
makes and a builder finishes, what research and selling set off, a side's upgrades and starting money, a factory's
build menu, the starter units, and the RTS world it runs (`logic()`). A callback given it after the match has begun
reaches the world at once.

### Combat, a layer of its own

`combat` is what fights, whatever the genre — weapons and their bonuses, statuses, experience, healing over time,
shots, closing on a target, the auras below and the orders every side gives — on `core` alone, so a world that is no
RTS's fights with it: a `GameLogic` that is an `ArmedWorld`, its `armoury()` the world's arms settings — the weapons by
name, the target rules, the weapon bonus table, how often weapons look, what is shown when hidden, the guard rules —
with `CombatModules.withDefaults()` for its modules. `RtsSimulation` is one, and its `addWeapons`, `findWeapon`,
`setTargetRules`, `setWeaponBonuses`, `setTargetScanFrames`, `setGuardRules` and the rest are its armoury's, doing
what they did. A side's own damage bonus is asked of a player that is an `ArmedSide`, as `RtsPlayer` is, and a unit's
of its `DamageModifier` modules as ever; whether a contained thing fires from its hold, of every `Hold` in the world,
as `ContainModule` is. `CombatModuleGroups.PROGRESSION` is the editor's group for experience, the word
`RtsModuleGroups.PROGRESSION` names.

### The RPG, a library

`rpg` is to an RPG what `rts` is to an RTS: the mechanisms every RPG shares, on `combat`, with the rules left to the
game. It is duke-dungeon's own, which already ran the RPG half, and what tied it to that one game came out on the way:

- **The settings it read are records it is handed** (`SkillBook.Rules`, `Bow.Defaults`, a storey height, a level
  step), the way `rts` takes `SellRules` and `GuardRules`.
- **A seal is the game's.** Everything that hurts, mends, moves a caster or lends an aura asks `Seal.parts`; what parts
  two places — a keep's shut gate, a ward — is a rule, so the game answers it.
- **Loot is drawn from the world's `LogicRandom`.** The dungeon drew each death from its own seeded generator and the
  monster's id, so a drop did not depend on the order of deaths; the world's stream does, but it is the one every
  machine of a lock-step match and every replay draws in the same order, and it is saved with the world. The owner's
  call. A game that wants its drops apart from the rest of the simulation's chances keeps its own `LogicRandom` and
  hands that in.
- **Item kinds are open words.** `ATTACK`, `HEALTH`, `ARMOUR`, `MANA`, `ATTRIBUTE` and the three extras are the
  ones a hero's figures read (`Stat`); any other word is the game's to add up. Being a key is what an item does —
  `Use = UNLOCK` — not what it is.
- **Tier, not depth**: a floor, a zone, a level — how far into the game a drop is made.
- **A hero's blow is his own.** It was his side's weapon bonus, an `RtsPlayer`'s, standing in for him while a player
  commands one hero; it is an `AttackBonus` on him, so `rpg` needs nothing of `rts`. A blow multiplies it among the
  unit's modifiers rather than after them, so its last bit may differ from the dungeon's own.
- **What stays the game's**: the run, its floors and their generation, the keep and the spawner, the world's blocks, the
  story and the words. The hero card on the wire went with the client, beside the hero panel (`HeroCard`, below), and
  single-hero control with it. An RPG flavour has not been made: an RPG still runs on `RtsFlavour`.

### The client, split

The client is one 3D client with each side's part of the window beside it, as the proposal for the split has it. The
line between them is what a part reads or sends that only its side has words for, and nothing else:

- **The RTS's part is small.** After the first two steps everything the RTS's window draws speaks `core`'s views — the
  command bar, aiming, the ghost, the drag box, the rally marks — and so stays the client's, for any game: an RPG's party
  may be drag-selected, and its buttons aim. What only an RTS has words for is the rally point and the build menu, which
  send the RTS's own orders; that is `rts-client-3d`, and it is where the RTS's panels go as they come.
- **The RPG's part is the hero card's two ends.** The panel reads the card off the status line, and `HeroCard` writes
  it, so the format lives in one place. The bars over the world and the casts' knocks read fields of the same line that
  are the client's own conventions for any game's creatures, and stay the client's; the card's other users — the
  portrait, its sounds, the pause menu's depth and rank — go with the panel. The armed key's reach ring stays the
  client's: an RTS's abilities have reaches too.
- **Single-hero control** is the client deciding who the orders go to, and saying so: an RPG's part names the hero —
  the one the status line's bars field names — and every order the window gives goes to him, while the selection goes
  on choosing what is shown. The runtime judges a click for who takes the orders. Nothing in the simulation changes:
  the orders name the hero as any order names its units.

### A weapon's shots told to its own thing

A module of a shooter that is a `ShotListener` is told each shot as it is fired (`onFired`), and each blow of it as it
lands — a direct hit, a carried shot coming down, each thing a blast catches — with what the blow took after armour and
the body's scale (`onDealt`): the frame a swing strikes, and what a lifesteal takes its share of. `BodyModule.worthOf`
is that number, asked before the blow is taken.

### Auras

`AuraUpdate` is the reference's `PropagandaTowerBehavior` as a mechanism, which a leader's bonus and a fountain are as
well. Every `PulseFrames` it looks who is within its `Radius` along the ground — its side and its allies, or whom its
`Affects` names in a blast's words (`ALLIES`, `ENEMIES`, `NEUTRALS`, `SELF` for its own thing, `NOT_SIMILAR`,
`NOT_AIRBORNE`), of its `Kinds` and of none of its `ExceptKinds`. Each thing found holds its `Words` for as long as it
stays — what a `WeaponBonus` line, an armour set or a weapon set reads — and is given back its `HealShareEachSecond` of
its most health, a little every frame, from one aura at a time: `BodyModule.healFromOne`, the reference's
`attemptHealingFromSoleBenefactor`, a heal taken from one healer until that one has stopped for its frames. A thing no
longer found gives the words back at the next look, but for a word another aura still holds it in, so where two
leaders' reaches meet, leaving one takes nothing the other gives. Its `PulseEffect` plays riding its thing at each look,
and its thing's `AuraListener`s are told who was found — what a fountain's mana or a pulse shown over each head needs.
It gives nothing while its thing is dead, disabled, sold, hidden or in a hold it does not fire out of, nor while it is
being built, and takes everything back then, when its thing dies, and when it is taken off its thing — a skill given
up.

```
AuraUpdate
  Radius = 150
  PulseFrames = 60
  Words = [ENTHUSIASTIC]
  HealShareEachSecond = 0.01
  ExceptKinds = [STRUCTURE]
  PulseEffect = PropagandaTowerPulse
End
```

### A layer that renews, in data

A `Layer` block may say `Renews = true`, and its `fields()` hand it on as `renews`, as they hand on `follows`: an aura
that is carried to a new cast's end (`EffectLayer.Builder.renews`) is asked for in a game's files, where a block saying
it was refused. A block that does not say it hands on nothing, and is drawn as before.

### A press on a thing answered as the game's own order

A button that aims at a thing may name the game's word its press there is answered as
(`CommandButton.answeredAs("use")`): pressed on a thing, it is marked and voiced as a click giving that word on the
thing is — the ring of the game's own orders in their colour, a move's arrowheads where the look rings none, the thing
flashed, or nothing (`Visuals.wordMark`), and the word's voice (`Visuals.orderAnswer`) — where it was answered by the
attack's ring, as if the thing were to be fought: a key used on a gate is no attack on it. A button naming none is
answered as an ability aimed at an enemy always was, and the constructors a game calls build one as before.

### A walk that stops short says so

A mover whose way bodies shut goes as near as they let it, and a walk that ends short of where it was sent says so
(`MoveUpdate.stoppedShort`), where four of its ways of ending left it neither arrived nor short:

- **A goal no zone of its holds** — a building, a gate, the usual end of a walk up to a thing — is gone for by a search
  to the nearest cell of its zone that, where the movers on the ground shut that cell or every way to it, ends at the
  nearest cell it reached: sent at a building whose doorstep a still enemy stands on, it walks up beside him, where it was
  told at once that nowhere was nearer than where it stood. A goal it can reach is gone for as before.
- **A route again round the movers it is stuck behind that finds nowhere nearer** has it stopped short, as a route given
  that leads nowhere nearer has; it stood with its goal kept, not moving and not short, until something else moved it.
- **Held between bodies**, it plans round all those it has been held by while it comes no nearer where it is going — added
  up, not replaced — where it planned round each in turn and was sent from one into the other: so it gets round them,
  finds there is no way round them all and stops short, or, held again only by those it plans round and no nearer for
  its stuck limit, walks through them a while, and through them already, stops short.
- **A step aside** goes on afterwards with the walk it was on whatever kind it was — to a place, exactly onto a point (a
  thing to take or use), or into a band round a thing — and through a second step aside as through the first, where a
  walk exactly to a point was dropped and its point still named as where it was going, so that it read as arrived.

A walk none of this touches goes exactly as before; one that met any of it ends differently, by design.

### Where the bottom panel stands, told to a game's painter

The `Canvas` a game's `Painter` is handed says where the client's bottom panel stands this frame
(`Canvas.bottomPanel()`): the bar across the foot of the window, in the canvas's pixels, as tall as it is drawn — a
window too narrow for its blocks squeezes it below the design's figure, which a game copying `192 × scale` missed — and
null while it is hidden, as `barOf` says where a thing's bar is. A game keeps its own marks, and its pointer, off it by
asking rather than by copying the panel's height. The blocks a game stood elsewhere are not in it.

## 0.7.0

Never published: what it lists ships in 0.8.0.

### What to change

- A game that names no window size (`Duke3D.window`) opens a new player's window at the monitor's own mode, filling
  the screen, where it opened a 1280 × 720 window; the choice is written into his settings as if he had made it. A
  game that names a size, and a player who chose one, open as before.
- `Tileset.wall` and `corner` take several paths (`String...`): a call with one reads as it did, but a game built
  against 0.6.0 is built again.
- A glTF model with no texture is drawn in its own base colour under its look's `Tint`, where it was drawn in the tint
  alone — white where the look named none. A look that named a `Tint` to stand in for the model's colour drops it, or
  the colour is laid over twice. A model with a texture, its own or the look's, and a model of any other kind of file,
  are drawn as before.

### Large maps

A route search keeps its arrays on its thread from one search to the next, made fresh for each by a stamp, where it
made five the size of the map every time — 380 KB a search on a 160 × 120 floor, many searches a frame. Routes are the
same to the bit.

The fog's light is worked out again only where what is open changed, a cell eases only until it has arrived, and the
fog's picture redraws only the texels near cells whose light moved: on a 160 × 120 floor, 2 ms a frame whether the hero
walked or stood became 0.07 ms walking and 0.01 standing. `Fog.texelsPerCell` draws the picture at that many texels a
cell, made anew to the size of each map, so a large floor is as sharp as a small one; 0, the default, keeps the fixed
`textureSize`.

The minimap's ground is one picture, a texel a cell, on one quad, repainted only where the player's knowledge changed,
where it was a square a cell — nineteen thousand things drawn one at a time on a 160 × 120 floor, each given its
material again every frame. The colours are the squares' own.

A kit's floor is gathered into chunks of 16 by 16 cells, one geometry for each material in each, its vertices where
the pieces stood, where it was a geometry a piece under a node a cell: a 160 × 120 floor drawn as 240 things rather than
41,000, and a scene of 320 spatials rather than 102,000 for the frame to walk. The relief bends the gathered meshes in
place, where it copied every piece's mesh to bend it. The fog leaves a chunk out when all of it and a cell round it is
dark, asked of the chunks near where the light moved.

### A model's own colour

The client dresses every thing's model in a material it can light, the look's `Tint` over its colour map — the look's
texture, or the one the model came with. A glTF model with neither was drawn in the tint alone, so a key made of one
silver material, `baseColorFactor` about 0.24 grey and no texture, lay near-white. Each piece of it with no picture
now keeps the colour its file gives its surface — glTF's `baseColorFactor`, which jME's loader holds as `BaseColor`, or
`Color` on an unlit surface — as a textured piece keeps its picture, and the tint multiplies that; a thing carried in
a hand the same. Its alpha comes with it, so a blended or cut-out surface is as clear as its file says.

### Cells of different looks

A map whose record is `Looked` names a look for each cell — a theme the game registered, `lookAt(cx, cy)`, null for
the map's own — and each cell of a kit's floor is drawn from its own look's kit: its floor, its lid, what stands on its
rock and the faces of it, each by that kit's own numbers, so looks modelled at different sizes lie side by side. A piece
between two cells is drawn by the one it belongs to: a wall against rock, and the post in a notch, by the rock. The
fog's colour turns to the look under the point the camera looks at, over about a second. A still thing — a pillar, a
chest, a fountain — is drawn as the look of the cell it stands on draws it (`Visuals.Theme.unit`), its clips, sounds
and death with it, or as the game drew it outside any look where that look names none: a wood's pillar stays a bare
tree though the floor's look is a cave's. What moves is drawn as the floor's look draws it, wherever it walks. A map
that names no looks is laid as it always was.

### Scenery

A map whose record is `Dressed` lists scenery (`MapScenery`): a model, where it stands in cells, its facing, scale and
tint, and a footprint. Each piece is laid with the ground under it — gathered into its chunk, on its floor and the
relief, left out by the fog with its ground — in the materials its model came with, and it is no thing of the
simulation's: nothing a frame, on no minimap, in no snapshot. A piece with a footprint stands in the way: a route keeps
a body clear of it by its true distance, in the cells it walks and the line it is pulled straight along
(`PathGrid.clearOfCircles`), and a ground mover's step goes no deeper into it than it already stands
(`GameLogic.setSceneryFootprints`, which `DukeGame.applyMapTerrain` feeds from the map, and
`World.sceneryInTheWay`). It closes no cell, so a body goes between two trunks wherever it fits between them.

### Maps walked finer than drawn

A map whose record is `Subdivided` is walked on `navigationCellsPerCell()` cells a side for each of its own: at 2, a
map of 10-unit cells is searched, blocked and stood on in cells of 5, so a knight goes between two trees whose trunks
leave it room, while the map is drawn a tile to a cell as before. Every rule counted in cells — beside, near enough, a
group's shared route — is still counted in the map's (`World.cellSize`), and so are the search budget, the searches
for a band, a way out of stone and a place to stand, and the most a mover's cells reach: a frame searches as much
ground as it did. How high the ground stands, the relief and its cliffs are answered at the map's own cells
(`PathGrid.subdivided`), so slopes and stairs stand where they stood. Its round still things — a cylinder's or a
sphere's footprint, the fountain and the pillar — are kept off by their true distance as its scenery is and close no
cell (`PathGrid.setObstacleCircle`), so a hero goes between two where he fits and comes up to one as near as his own
outline; a box still closes the cells it covers, and a step into any of them is refused by its shape as before. `GameLogic.setPathGrid(grid, k)` is the same
from code; the logic's `getPathGrid()` is the grid walked, `DukeGame.getTerrain()` the one drawn. A map that is not
`Subdivided` is walked on its own cells, to the bit as before.

### A kit's walls of several models

`Tileset.wall(String...)` names several models for a kit's wall — rocks, trees, bushes — and each placement, and each
member of a clump, takes one by the settled number of where it stands, so the same map draws the same ones in the same
places every time; `corner(String...)` the same for its posts. They share the wall's numbers, so they are modelled
alike. One is the wall there always was.

### The hero bar's lettering, sharp at any scale

The hero bar's words may be drawn in a face the game names: `Lettering` and `TitleLettering` in its `PanelLook`, each a
font file (TrueType) by its whole path. Each line is baked from it at the pixel size it lands at on this window — its
design size times the bar's scale — and drawn one pixel of it to one of the screen, where a bitmap font drawn through
the bar's scale is resampled and soft. A face is loaded once, its kerning measured once and scaled to every size it is
baked at, so a size costs a few milliseconds and a bar rebuilt at a resize bakes nothing it already has. A bar naming
none draws in the bitmap fonts as before, and `BitmapFontBaker`'s files are the same to the byte. The card that opens over a slot is lettered the same
way, its name in `TitleLettering` and the rest in `Lettering`.

### An aura follows its status

An aura layer that `renews` (`EffectLayer.Builder.renews`) is carried to a new cast's end when it is cast again on somebody
it still burns on — a stun given again wears its stars to the second stun's end — where one that does not is dropped,
as a skill's look cast on every blow it lands is. A continuous layer on somebody stops being made at its span, as one
on a spot does, where it went on for another of its lives.

### A creature's own level

A creature may carry a level of its own on its bar: the game names the start of a word in its `UnitBarLook`
(`withLevelWord("level:")`) and sets `level:7` on the creature (`GameObject.setCondition`), and its medallion shows 7
where it showed the floor's depth. The hero keeps his own level, a creature holding no such word the depth, and a game
naming none sees its bars as they were.

### Clicks and bars on a hill

A click on the ground — an order, an aimed skill, what the pointer is over — lands where the pointer is on a relief of
hills. The ray under it is walked from where it comes down to the map's highest ground, half a cell at a time, to the
first ground it meets, and halved down onto it. It was met with a level plane and settled onto the ground from there,
which on hills landed past the cursor: the plane at zero lies behind a rise the ray has already struck, and on a steep
face the settling never settled.

Every drawing on the ground lies over its rise and fall: the rings — a skill's reach and blast, the ring round what an
order was given on, the flash of an attack — and their washes, a shot's lane, an aim's picture and a ground picture,
an order's arrowheads and the disc under a selected thing. Each point of one stands on the ground under it, no more
than two units from the next, where they were laid flat at the height under their middle — or, for a picture, on eight
cells however large it was — and a slope climbed through the half of them uphill. A disc under a thing in the air lies
on the ground under it.

A thing's bar floats over its head wherever its feet stand, up a hill or down one. The bars drawn in the game's own
look floated at their model's height over zero, sinking under a hero walking uphill; the plain bar always stood on the
feet.

### The window's size, at once

The settings screen's Size is taken by the window as it is chosen — the move `Duke3D.display` makes — and put back by
Cancel, where it waited for the next launch: a player whose saved size was far smaller than his monitor no longer
plays a blurred picture until he restarts. An Anti-aliasing row (off, 2 or 4 samples a pixel) is kept for the next
launch, when the window is made with it; under the sun's shadows the world is drawn through a pass that takes none.

The minimap shows in the hero bar's socket on a wide window. Past about 1440 pixels the design's bar is drawn larger
than 1.1, and the minimap, laid at a depth of its own, was drawn under the hole cut for it: the bar's depths grow with
its scale. It is laid at the depth the bar hands out beside the socket's place (`HeroPanel.minimapRect`).

## 0.6.0

### What to change

- `DukeGame.pressCommand(id, place, target)` is `pressCommand(id, place, facing, target)`, `setAim(id, place)`
  is `setAim(id, place, facing)`, and an `aimFits` lambda takes the facing too: `(button, place, facing) ->`.
  `CommandPress` carries the `facing` between `place` and `target`.
- `World` has `random()`. Only `GameLogic` implements it in this repository; anything else that does must too.
- `ObjectStatus` has `AIRBORNE`, `HELD` and `SOLD`: a `switch` over it with no `default` needs the cases.
- `GameLogic.checksum()` mixes in a thing's statuses when it has any. A world where nothing has a status sums
  as it did, so old goldens and replays hold; one where something is `HELD`, `AIRBORNE` or under construction
  sums differently than it did in 0.5.0.
- `GameMessage` has `Sell`, `AttackMove`, `Guard`, `Evacuate`, `ExitContainer` and `GameOrder`, each with its
  line in `CommandCodec`: a `switch` over it with no `default` needs the cases.
- `DamageType` is no longer an enum (see below), so `DamageType.values()` is gone: the set is open, and a game
  that walked every type — duke-dungeon's `GrowableBody` does, to armour a hero against all of them — names
  the types it means.
- `ObjectDied` carries the death type, the killer, the facing and the killer's side: `new ObjectDied(frame, id,
  template, player, position, deathType, killer, orientation, killerPlayerIndex)`, the killer `null` and its side
  -1 for a death by no one. Only the engine posts one. A test that makes one adds them; the form without the
  killer's side is kept, and means nobody's. `Death` has `killerPlayerIndex` beside the killer the same way.
- A side's money keeps books. `RtsPlayer.deposit` is earned (`getEarned`) and `withdraw` is spent
  (`getSpent`). Money coming back is `refund`, which is taken off what was spent, and money handed over is
  `give`, which is in neither. `DukeGame.money` now gives. A game that deposits its own starting money or a
  script's gift, and does not want it counted as earned, calls `give`.
- `DukeGame.runHeadless` feeds a replay (`playReplay`) before each step, as the engine's own loop does: its game
  takes the recording's input and not live input, and a checksum that no longer matches is reported. It used to
  step a replay's game on live input.
- The weapon bonus table's lines are summed as the reference sums them, `1 + Σ(multiplier − 1)`, where they were
  multiplied. A thing holding one word deals, reaches and fires as it did; one holding two or more gets less than
  the product (a veteran's 110% with a 125% upgrade is 135%, no longer 137.5%).
- `DukeGame.getLocalPlayerIndex()` is -1 once the machine has taken a watcher's seat mid-match (`watch()`).
  `GameLogic.checksum()` mixes in the players the map was revealed to, when there are any.
- The client tells `DukeGame.getSelection()` in every frame of a match, and in the order the things were chosen,
  whatever draws the HUD. With `Shell.drawnByTheGame()` it used to stay empty, and the order was a hash's.
- A cue with no file plays nothing; it used to throw when played. A save carries each thing's most health, and the
  players the map was revealed to on a `REVEALED` line that an older engine does not read.
- The client reads its own keys from a `KeyMap`, `KeyMap.standard()` unless the game gives one — the keys it
  always had. Two things are new with it: a letter the command bar shows on a button presses that button (after
  the game's own letters and its map), and Enter or Space put the camera on the player's own units at once.
- `World.findPath` may answer `null`: the frame's path searching is spent, and the mover asks again next frame.
  `MoveUpdate` waits its turn walking the route it had; a module of a game's own that asks for a route does the
  same.
- A `PursueUpdate` with `RepathFrames = 0` planned again every frame; it now plans only when it must — no route
  yet, the target more than a cell from where it planned to, the route used up. A number keeps it on a schedule
  besides, staggered by id.
- Every blow that does harm posts `ObjectHurt`, before any `ObjectDied` it causes: code that took the first event
  of a blow for its death filters for `ObjectDied`.
- `NetMessage` has `LoadProgress`, `ChatLine` and `Resent`: a `switch` over it with no `default` needs the cases.
  Machines of a network game run the same engine: the welcome line now carries the host's settings encoded, a
  guest's join line the port it listens on, and the host names every guest's (`DUKE-PEERS`) before it starts.
- A player who leaves a network game is told (`DukeGame.onPlayerLeft`, `LockstepGate.onPlayerLeft`) as the frame
  they left from runs, on the simulation thread and on the same frame on every machine, so the callback may change
  the world — hand the side to an ally with `handOverAll`. It used to be told when the news came in, a frame that
  differed from machine to machine. A guest whose host leaves plays on, the next player relaying, where it used to
  stop with CONNECTION LOST; in a match of two the one left plays on alone.
- A harvester that moves is paid only once it stands beside its depot, where a trip that ended anywhere used to be
  paid. It loads at the pile it walked to, topping up a part load, where it took from whichever was nearest then;
  and one that flies flies to its work (`getLocomotor()`), where it only ever walked.
- A `SoundSink`'s music is a handle it hands back (`Playing music(path, gain)`), which is what lets one track fade
  while the next plays; the interface is the client's own, so only a test's sink changes. `musicOnce` and
  `Playing.ended` are defaults.
- A right click gives up an armed button wherever the pointer is, and so does Escape. A right click off the
  world's part of the window used to do nothing.
- The model a thing is drawn with is chosen by the words it holds as well — `UnitView.conditions`, whatever the
  game set on it with `GameObject.setCondition` — beside the world's and those its health decides. A template
  whose `Models` name a word its things hold now draws that model where it drew the plain one.
- The client keeps a model's glTF `BLEND` and `MASK` when it dresses the model in its own lit material: a
  blended material is drawn in the transparent bucket without writing depth, and a masked one is cut out at its
  cutoff. Every dressed material used to be drawn opaque.
- `Locomotor` has `leave(way, destination)`, the first leg a unit walks out of its maker; a mover of a game's own
  that does not implement it goes straight to the destination, as its `moveTo` does.
- `GameLogic.spawn` is final. Code that ran after a spawn by overriding it overrides `onSpawned(thing)`, called once
  the thing's place, owner and a setup's settings are in (`World.spawn(template, place, player, setup)`).
- `ObjectStatus` has `HIDDEN` and `UNSELECTABLE`, and `EffectList.Entry` has `Debris`: a `switch` over either
  with no `default` needs the case.
- A winged flier arrives on the frame it passes over its goal, going wide and coming back to one inside its turning
  circle, where it used to count itself arrived as soon as the goal was inside the circle; and one given nothing
  circles where it is, where it used to fly straight on.
- `World.standingNextTo` aims at the nearest point of the target's outline, not its middle, so what closes on a box
  from off its corner stands beside it rather than short of it.
- The side's power surplus counts every `PowerModule` of a thing, not only its first, and none of a thing lying
  dead. A builder handed to another side gives up its build order that frame.
- A click, and the pointer, pick the pieces of a thing drawn now, each as the box round its own mesh turned with it,
  the nearest hit along the ray winning — no longer the world-axis box round the whole model and the nearest middle.
  A click on the ground beside a thing, inside that old box, now gives the move.
- A thing with a line (`GameObject.setSpan`) is in every player's snapshot, fog or not, as the ground under it is.
- `GameLogic.checksum()` mixes in a thing's damage scale, own sight, protection and floor when they are set, and a
  closed deck: a world that sets none of them sums as it did.
- A harvester its player gives any order but `workAt` stops working where it is, its load kept, until the next
  `workAt`; it used to set off again by itself. It loads only while it stands beside its pile, and `workAt` keeps
  one place, the last named, pile or depot: told its depot with any load, it delivers it at once.
- Selling a building of a shared hold no longer lets its passengers out: it leaves the network that frame and they
  stay in it, out beside it only where it was the last. A passenger let out comes out on clear ground outside its
  holder's footprint, or at the holder's `ExitBone`, where it used to come out 5 from the holder's middle.
- `EdgeScroll` measures from the window's own edges, the bottom one under a bar of the game's own included, where it
  measured from the world region's, and scrolls nothing while the pointer is outside the window. The pan keys show
  the scroll pointer too.
- A new match starts with the player's camera unturned and at its start distance, where it kept what the last match
  or the backdrop left. The eye stands exactly its distance back along the line of sight, where it stood 0.9986 of
  it, so a `GameCamera` zoom is the eye's distance.
- The pointer over what the game's canvas takes (`CanvasInput.take`), or off the world's part of the window, is
  `Point`, and an armed aim's own pointer shows over the world only. The client's minimap outlines the world
  region's corners, where it outlined the window's.
- A ground mover sent to a place ends on the nearest block of the ground's cells it may have and can walk to, as the
  reference's pathfinder places it, and holds that block as its own. A radius-7 mover sent to (352, 352) stops at
  (350.5, 350.5), and two sent to one point stop 20 apart instead of on one another. A move into something (entering
  it, docking at it, closing on it) goes exactly there with `Locomotor.moveExactlyTo`; the engine's own errands
  already do. A test that expects a mover exactly on the point it was sent to measures from its block's point
  (`Block.of(radius, cellSize, x, y).point(cellSize, z)`). `MoveUpdate.getGoal()` is still the place its order named,
  and `getDestination()` is the block it walks to.
- Ground movers no longer shove or swerve round one another. One is held by the one it drives into and slows to what
  that one allows. It plans a route round after two seconds, and the lower of two stuck on each other steps aside.
  Legs pass legs. Buildings and other things that do not move stay solid as before. A route costs its turns and takes
  a diagonal past one open side of it, so of two routes of one length it takes the one that turns less.
- A mover whose data names a `Gait` moves by it. `MoveUpdate.Data` has acceleration and braking (and their damaged
  values), the share of health below which it counts as damaged, least speed and least turn speed, close enough,
  whether it backs up, its gait, and its path and move priorities. One that names none moves at once and turns as
  things always did.
- A `MoveTo` naming several units places them as a group (`RtsSimulation.getGroupLayout()`, `GroupMove` unless the
  game sets another). It used to send every one of them to the one point. `MoveTo` has `click`, the player's own
  click, written `,click` on the wire; an older line reads as not a click. The client posts one `MoveTo` for its
  selection where it posted one per unit round the click.
- A click on open ground moves a lone selected unit that has a production queue; it used to make the click its rally
  point. In a game with a ground-order rule (`DukeGame.groundOrder`) the client never makes a rally point of its own:
  a click the rule gives no word is a move. With nothing selected that can move and no word, the click is refused
  (`Deny`) and sends nothing.
- A drag box takes the player's units and leaves his buildings out, and takes one thing of another side's alone in
  it. A box with nothing in it to take keeps the selection. It used to take all of his and let an empty box clear
  the selection.
- `World` has `takePlace`, `holdPlace`, `keepsCells`, `letPlaceGo`, `holdsPlace`, `markStanding`, `placeAside`,
  `stillAlliesOn` and `runsOver`, a `findPath` that goes round movers it names, and a `findBlocker` that says
  whether the mover is passing. `Locomotor` has `moveExactlyTo` and `moveThrough`, and `Module` has `keepsBusy`.
  All of them are defaults: only a world or a mover that keeps ground cells implements them.
- A factory's one `Door = Door … End` is written `Doors = [Door … End, …]` in a block; one made in code with a
  single door is made as it was.
- A passenger lends no sight while it rides, unless its hold says `PassengersSeeOut` (a garrison): a transport's
  passengers used to go on seeing from where they got in.
- A blast reaches each thing's bounding sphere, half its height up, not its middle: a thing at the edge of a blast is
  caught where it was missed. `NOT_SIMILAR` spares only the allies of the template of what went off, where it spared
  every thing of the shooter's template, and a blast that does not say `SELF` spares what went off and what made it.
- A weapon whose range less a quarter cell is under a cell closes until it touches, and `WeaponFired`'s contact
  flag asks the weapon by that rule, where it used the reference's older one.
- `World.standingNextTo` measures from the footprint the mover will stand in, turned the way it will face. An
  exact move goes on onto its point once close enough, where it stopped its close-enough short.
- `GameLogic.getObjects()` hands out one copy until the objects next change; a copy handed out stays as it was.
- A still thing turned or moved has its footprint laid again before the next route (`ObstacleRules`, every still
  thing in the way unless the game says otherwise, as before).
- `GameLogic.checksum()` mixes in a thing's producer and its own fog range when it has them, and a save carries
  both; a world where no factory made anything and nothing set a fog range sums as it did, and an older save loads.
- Under `RIGHT_COMMANDS` a game's `RightDrag` scrolls with the right button held, the order given as it is let go
  as a click, where the button ordered the moment it went down. A shift-click on one of the player's own things
  selects it even where the game names a word a click on it gives, and the force-attack key's click sends a forced
  attack (`AttackObject.forced`, `,forced` on the wire; an older line reads as not forced).
- A particle system at a bone its model lacks runs at the thing's own place, where it ran nothing.
- A thing the world keeps dead is drawn by its words and its health — its model, pieces, clip and tints — where it
  was drawn frozen as it fell, and what lay under it fades out over its frames from its death.
- A look's ground picture of no words stays under the picture its words choose, where it gave way to it.
- Every scorch mark is laid over the ground's rise and fall, shaded with the ground's ambient and half its sun and
  shrouded as the ground, where it was a flat unlit square at its middle's height.
- A laser look's tiling scalar is kept as written, where it was raised to 0.01, and a line's picture is tiled no more
  than 50 times.
- `MapArea` has `river()` and `riverStart()`, and `RtsModules` has `ToppleUpdate`, which a moving
  `CrushUpdate` pushes over. Both are defaults a game's own records and modules need not write.
- `GameLogic.checksum()` mixes in every side's money, what it has earned and spent, the words it was granted and its
  upgrades, and the logic's random numbers once any have been drawn, where it summed the things alone: every RTS
  world sums differently than it did, and a replay or a golden checksum recorded before is recorded again. A game
  adds numbers of its own with `checksumAlso`.
- A holder taken out of the world without a death takes its passengers with it, the same frame, where they were
  left in the world contained and held by nothing; the last of a shared network taken away takes its passengers
  away too, where they came out where it stood. `GameLogic` reaps again, the same frame, what the things it reaped
  took with them.
- An `Evacuate` lets no rider off its carrier, and an `ExitContainer` naming a rider does nothing; only the
  carrier's death or the game's own `unload` lets one off.
- With nothing selected that can move and no word of the game's for the click, only one structure of the player's
  selected alone is refused open ground; two buildings show the move pointer, and a click is answered as a move of
  nobody — its mark and the game's move hint — with nothing sent.
- `World.isBeside` also takes a mover sent beside a thing (`standingNextTo`) that has stopped within its
  close-enough distance of the point, the thing still where it stood, whichever way the mover faces.
- A mover counts as damaged at or below its `damagedBelow` share of its most health, where it was below it.
- A unit walking a move is neither stopped nor turned aside by `PursueUpdate` for a target its weapon picked
  itself, and lets it go once out of range; an ordered target is closed on as before.
- A box whose turn waits on another's footprint is held, not stuck: those frames no longer count against its
  progress, and it turns through after its 2 s rather than give its order up.
- A mover on a gait steers along its route (the reference's `Path::computePointOnPath`), passing a waypoint it went
  past or cannot turn onto, where it stepped onto each in turn; wheels within four cells of the end of their way for
  2.5 s brake and slide onto it. Routes that bend are driven along differently than they were. A mover that is
  stepping aside for another is not asked again by it, and one waiting its turn for a route holds nobody up and is
  asked aside by nobody; a search over decks uses the ground's zones.
- `Transport` has `drop`, a default; a guest told the host took it out of the game stops, disconnected, where it
  went looking for another relay.
- `GameMessage` has `ResumeConstruction`, with its `RESUME` line in `CommandCodec`, and `WeaponStatus` has
  `PRE_ATTACK`: a `switch` over either with no `default` needs the case.
- A unit closing on a target plans its route to the band its weapon reaches from (`Locomotor.moveWithin`, a search
  of at most 2500 cells round the target), where it planned to the target's own point; a goal too tight for its
  mover is reached through the nearest cell with room first. A ground mover held behind one standing still plans a
  route round it once.
- A builder that has put a site down keeps to it until it is whole, any order but another build ending its work,
  and a builder on its way to put one down counts against the thing's cap (`MaxSimultaneous`).
- A send to a peer whose link has just closed is a lost link, told as any lost link is, where it threw out of the
  frame.
- With the add-to-selection key held, a click on one of the player's own things already selected takes it out,
  where it kept it; a control group selected by its key, the next or previous unit, every unit and every one of a
  kind are answered with the select voice, where they were silent.
- A sound about a thing is heard from the thing's own height, and one at a place from the place's, where both were
  at height 0.
- A mover's step is held by the still things the `ObstacleRules` put in the way and by other movers, no longer by
  every still thing with a shape: under rules that leave a kind out of the way, movers pass through it. Under the
  default rules every still thing is in the way, as before.
- A ground light's sun (`Visuals.Sun`) stands at any pitch from -90 to 90 and points exactly so, where its pitch was
  held to 0..90 and its direction to 5 degrees up at least; a thing's light named below 5 degrees now points where it
  says.
- An `Evacuate` is told to its container's `OrderListener`s, and an `ExitContainer` to its passenger's, after the
  engine has applied it, where neither was told.
- A target a weapon's outline overlaps is no distance off, never less: inside any least range, and inside none where
  the weapon has none. A weapon with no least range used to find what it overlapped too near, and never fired at it.
- A hold of its own that dies lets its passengers out beside it the frame it dies, its riders dying with it, where
  they stayed in the world held by nothing; each passenger is dealt `DamageToPassengers` of its most health first,
  none by default.
- `Placement.Fit` has `ON_UNSEEN_GROUND`: a `switch` over it with no `default` needs the case. `Placement.check` has
  a form that takes the placing player, which `Construction.order` now uses; the old form, like
  `RtsSimulation.fits(template, place, facing)`, judges a site for no side and asks nothing of what a side has seen.
- `GameLogic.revealMapTo` puts every one of the player's `SightCells` in sight, where his cells had only what his
  lookers covered: `SightCells.sight` and a revealed viewer's `WorldSnapshot.sight` read `IN_SIGHT` everywhere, as
  `canSee` already did. The client drew a revealed player's map open before, and still does.
- A weapon with no target looks on its own clock (`RtsSimulation.setTargetScanFrames`), where it looked on the frames
  its id fell on in the world's round. At the default rate of 1 nothing changes. A game that set a rate above 1 now
  has each thing look first as it falls idle — new, its order done or stopped, its target gone — and then every rate
  frames, its first wait up to half the rate longer, drawn from the world's random numbers: a recording made with a
  rate above 1 plays back differently, and one weapon may be taken sooner or later than it was.
- The client's on-the-screen test for its selecting keys is the world's part of the window (`Duke3D.worldView`),
  where it was the whole window: a unit under a bar of the game's own is off the screen.
- A save carries the players whose map was marked seen on a `SEEN` line that an older engine does not read.
- Nothing else breaks. Every record that grew keeps its old constructors — `WeaponUpdate.Data`,
  `HarvestUpdate.Data` (and `NeedsDepot`, `WaitBy`, `FramesBeforeActs`, `FramesAfterActs`), `SupplyModule.Data` and
  `SupplyDepot.Data` (and `Dock`), `WeaponFired`, `Weapon` (and its own `Bonuses`, its
  `Affects` and second ring), `WorldSnapshot` (and `revealed`, `contextOrder`, `beams`, `rallies`, `effects`),
  `SoundBank.Cue`, `Sound`, `UnitView` (and `passengers`, `conditions`, `built`, `ridesOn`, `allied`, `span`,
  `mobile`, `drawnAs`, `wears`, `opacity`, `hostile`, `speed`), `MoveUpdate.Data` (and its gait and priorities),
  `GameMessage.MoveTo` (and `click`), `UnitBarLook` (and `plain`), `CommandButton`, `Upgrade`,
  `ProductionUpdate.Data` (and its `Exit`, `Door`s and `Words`, and `RefundsPriceNow`), `ProductionUpdate.Queued`,
  `PlacementRules` (and its `SiteWords`), `Visuals.ClipState` (and its picks, `idles` and distance),
  `ContainModule.Data` (and `PassengersFire`, `RiderBone`, `PassengersVanish`, `ExitBone`, its exit path,
  `PassengersSeeOut`, `RiderKinds`, `ShowsPassengers`, `RiderTurret`),
  `OrderMark` (and `ContextColour`), `RtsTemplate` (and `FogRange`, `SeenByAllWithin`, its fence), `Shot`,
  `EffectList.Debris`, `GameMessage.AttackObject`, `ActiveBody.Data`, `ExperienceModule.Data` (and
  `LevelHealthBonus`), `TextFloated`, `HitNumbers`, `WeaponSlot` (and its sources), `MomentWords` (and
  `preAttack`), `WorldSnapshot` (and `sight`, `aimMarks`, `unseenEvents`, `hiddenUnits`, `streams`), `UnitView`
  (and `remembered`, `turrets`, `lift`, `yaw`, `corners`), `CameraFrame` (and `edgeShare`), `SoundBank.Cue` (and
  its reach and voicing), `MoveUpdate.Data` (and its surfaces and class locomotors), `ObstacleRules` (and `laid`),
  `PlacementRules` (and `standsOver`, `seenGround`), `DukeGame.StripPiece` (and its `Mapping`), `ContainModule.Data`
  (and `DamageToPassengers`), `WeaponSet` (and `WeaponLockSharedAcrossSets`), `WeaponUpdate.SlotNow` (and its weapon
  and clip), `WeaponUpdate.Data` (and `TargetScanFrames`) — and every new field left out means what the old record
  did. `SocketTransport` and `HostTransport` run over lines of a `LineChannel`, a socket's
  own wrapped as one, so a game that uses sockets sees no change.
  `PlacementRules` keeps its constructors too, `siteAtOrder` left out as before.
  A template that names no prerequisite, word or cap is buildable as before; a save from before granted words and
  computer sides loads.
  `Canvas.drawPicture(Picture, …)` is a default that refuses, so a game's own canvas compiles as it did.
  `ProjectileLauncher.launch(shooter, victim, damage, type)` and `DieModule.onDie()` are still called, through the
  forms that now say more. The static `Duke3D.launch` methods are shorthand for `Duke3D.of(game, visuals)...launch()`.

### A map seen at the start, sites on seen ground, locks across sets, clips, looks and the screen first

`GameLogic.markMapSeen` (`DukeGame.markMapSeen`) marks every cell of a player's `SightCells` seen and none in sight,
the reference's `revealMapForPlayer` for a match whose own option leaves the shroud out; his lookers open cells to in
sight as ever, and a save and the checksum tell it from `revealMapTo`. `PlacementRules.seenGround` refuses a site
whose middle stands on ground its side has never seen (`Fit.ON_UNSEEN_GROUND`, the reference's `LBC_SHROUD`) — a
person's side's, or every side's — and `RtsSimulation.fits(player, …)` answers as his order would be. A `WeaponSet`
that says `WeaponLockSharedAcrossSets` keeps the lock and its slot when the set in use changes to it.
`WeaponUpdate.SlotNow` tells each slot's clip — its size and the rounds in it — and its weapon's name, for a game's
row of rounds. A thing looks for a target on its own clock, at its template's rate (`TargetScanFrames`) or the
world's, and at once as it falls idle (`RtsSimulation.setIdleTargetScanFrames`). The client's selecting keys try the
screen before the map where the game asks (`KeyMap.screenFirst`), and say which gave what they took.

### Weather for a match, steps, sites, roads and low suns

`DukeGame.weather(FallingWeather)` sets a match's falling weather, or clears it — kept by a game with no window and
nothing in the checksum — drawn as camera-facing squares of its size in world units, one every one-over-density. A
mover's step is held only by what the `ObstacleRules` put in the way. `PlacementRules.standsOver` names the kinds a
site may stand over, and `RtsSimulation.onPlaced` (`DukeGame.onPlaced`) tells the game the frame a site is put down,
for it to clear what the site stands over. A strip piece may lay its picture by one straight mapping of the ground
(`StripPiece.Mapping`), cut rather than stretched. A ground light's suns stand at any pitch, level or below lighting
only the faces turned toward them.

### Holds that hear their orders, channels a game opens, and a relay with no seat

An `Evacuate` and an `ExitContainer` reach the `OrderListener`s of what they name. A network session may run over a
duplex channel of text lines the game supplies — a WebSocket through an HTTPS gateway — for a guest
(`MultiplayerSession.join(channel)`) and for a host, one channel a guest (`host(guests, …)`); `LineChannel.pair` is
two ends in memory. `MultiplayerRelay` relays a game it does not play: every seat a guest's, the host's decisions made
with no simulation of its own, every message heard in order for a replay and the checksums, and the end told once
every seat has left.

### Weapons: a locked slot, aiming, a pitch and a least range, and a wind-up

An order may lock a unit's weapon to one slot of its set in use, until the attack is over or the slot's clip is empty,
or until another lock (`WeaponUpdate.lock`, `GameMessage.AttackObject`'s `slot`); a slot names the sources that may
pick it by themselves (`WeaponSlot.autoChooseSources`: a player's order, the game's, none), and an order says its
source (`OrderSource`) — the reference's `setWeaponLock` and `AutoChooseSources`. A weapon fires once every
`WeaponAim` module of its thing says it is aimed. A `Weapon`'s `MinTargetPitch` and `MaxTargetPitch` keep it off what
stands too high or low; its `MinimumAttackRange` fires at nothing nearer, a unit too near backing away to it and one
that cannot letting it go. `PreAttackFrames` winds up before a shot, a clip or an attack (`PreAttackType`), the thing
holding its moment word meanwhile (`MomentWords.preAttack`), and `LeechRange` keeps an attack's reach once begun.
`ExperienceModule.setExperience` sets a rank down as well as up.

### Routes to a fight, builders, sites and how long they take

A mover closing on a target walks to the band its weapon reaches from, searching a band of cells round the target
rather than the whole map (`Locomotor.moveWithin`, `World.findPathWithin`). A builder keeps to its site until it
is whole; another builder of the side takes up a half-built one (`GameMessage.ResumeConstruction`). How long a
site and a factory's job take is asked every frame of a `BuildLength` module, work done kept as it changes.

### What a player has seen, and still things remembered

`GameLogic.setSightCells` keeps what each player has seen of the map, by cells, lingering a while after, and what
he sees and may target follows it; the snapshot carries it (`WorldSnapshot.sight`) and the client draws the fog by
it (`Visuals.fogBySight`). Still things seen once are drawn as last seen while their ground is fogged
(`DukeGame.remember`, the reference's ghosts), and things out of sight are kept in view a while
(`keepOutOfSight`: 60 frames, 150 dead).

### Ground of classes

A cell may hold a class of ground the game names (`PathGrid.setGroundClass`), and a still thing may lay one over
its footprint by a word or a kind (`ObstacleRules.laid`) — water, a cliff, rubble. A mover enters the classes its
locomotor names (`MoveUpdate.Data.surfaces`) and moves by a locomotor of its own on each (`classLocomotors`): its
routes, zones and steps read the ground as it may walk it.

### Things drawn: clips stood still, turrets turned, lift, yaw and wheels

A look's clips stand still while its thing holds words it names (`UnitVisual.stillWhile`). A game's `Turret` says
how each of two turrets stands turned and pitched, the view carries it, and a look turns the bones its words name
(`UnitVisual.turret`). A thing may be drawn lifted and turned beside its facing (`GameObject.setLift`, `setYaw`), and
its wheels raised at their corners (`setCorners`, `UnitVisual.wheelCorner`) — all of it drawn only.

### The picture: gamma, shadows, weather and streams

`Duke3D.gamma` draws the whole picture through the reference's gamma ramp. A look that casts
(`UnitVisual.castsShadow`) throws the sun's shadow onto the ground and every model, multiplied by the game's colour
once however many overlap (`Duke3D.shadowColour`), cast from no lower a sun than its least height; `Duke3D.shadows`
turns them off and on. `Duke3D.weather` lets flakes fall round the camera as the reference's snow falls. Things may
ride a named stream (`World.rideStream`, `breakStream`), drawn as one ribbon through them, broken at its gaps
(`Visuals.stream`).

### Sounds: from the simulation, where they are heard, and how each play varies

`World.sound` plays a cue at a thing or a place, held going while asked again (`SoundPlayed`). A game's
`SoundBank.Hearing` places the listener between the point looked at and the eye, takes a share off placed sounds
while the eye is far, and names the ranges and the floor a placed sound is heard within; a cue names its own
(`Cue.reaching`) and may be heard through fog (`DukeGame.hearThroughFog`). A cue's `Voicing` varies each play's
rate and loudness, plays attack, sound and decay after a pause — a loop pass after pass — and keeps a thing to one
voice at a time.

### The player's hand: presses, ghosts, selection, the screen and the window

A press the simulation refuses is told to the game (`DukeGame.onPressRefused`). A ghost may be drawn as its
building, lit and in its placer's colours, tinted while refused, and the answer about its place may mark rectangles
of ground (`Visuals.ghost`, `DukeGame.aimAnswer`, `AimMark`). Selection follows the reference: a shift-click
takes a selected thing out, the client's own selecting keys answer with a voice, a thing may be in one control group
at a time (`KeyMap.oneGroupEach`), and the drag box and the ring under selected things are the game's to set
(`Visuals.dragBox`, `selectionRings`). A game's painter may ask where a point of the world and a thing's bar are on
the screen (`Canvas.screenOf`, `barOf`), and hears the control groups (`DukeGame.getControlGroups`). The camera may
be kept back from the map's edges by what its view shows (`CameraFrame.edgeShare`), and a game may set the window's
size and fullscreen while it runs (`Duke3D.display`).

### Holds: riders by kind and on a turret, passengers shown, and a hold taken away

A hold may ride only some kinds at its `RiderBone` (`RiderKinds`), the rest sitting inside, as the reference's Helix
carries soldiers inside and one add-on on top (`ContainModule.rides`); may seat its riders on its turret
(`RiderTurret`), turned as a game's `Turret` module says its turret is; and may show its passengers where the game
stands them (`ShowsPassengers`), clicked as the hold — the reference's fire base. No order lets a rider off. A holder
taken out of the world takes those inside with it.

### Which way a bone points

`Bones.pointingInFrame` and `pointingInWorld` (`Bones.Pointing`): which way a bone's forward axis points, about the
up axis and above the ground, read from the model file as its place is (`ModelBones.forward`) — a jet parked facing
its hangar bone, a missile launched along its silo's launch bone.

### A mark's gap, the ground refused, the latest alert, and a sound by its cue's name

A mark's gap below the plain bar, a share of its own height (`MarkPlace.gapShare`), is pinned at the reference's
numbers. Open ground is refused only to a lone structure. A game may set where the latest-alert control looks
(`DukeGame.setLatestAlert`), the client then moving it no more on its own. An `EffectPlayed` whose name is a sound
cue of the game's plays it at the place, heard as the cue's rules say, and following the thing it rides.

### Research told, the checksum, and harvesters: their range, their stands and their docks

Game code is told when research finishes (`RtsSimulation.onResearched`, `DukeGame.onResearched`). The checksum takes
in the sides, the random numbers and the game's own (`checksumAlso`). A harvester's search range may be set for one
harvester (`HarvestUpdate.setSearchRange`) and the game says which piles it may take (`RtsSimulation.setPileRule`);
it may stand `FramesBeforeActs` before its first act and `FramesAfterActs` after its last. A pile or a depot may name
a `Dock`: one harvester at a time, the others waiting by it in the order of their places, how many may wait, a place
to wait at and a place to act at (`Dock.Place`, a bone or a point from its middle) — the reference's `DockUpdate`.

### A network game that waits, and gives up

While the frame does not move, the session says whom it waits for and how long since each was heard from
(`MultiplayerSession.waitingFor`); the host takes out a player silent past the game's limit (`setSilenceLimit`), or on
the game's word (`takeOut`), as one whose link closed. `join` and `host` take a time limit for the handshake, and a
guest may say the port it listens on, should it have to relay — one a firewall can be told.

### Clips: none, by a thing's moments, several, and paced

A clip state may name no clip, the model standing in its own pose and its roles not standing in. A game may name
words for a thing's moments (`DukeGame.momentWords`, `MomentWords`) — moving, attacking, each weapon slot firing,
between shots and reloading (`WeaponUpdate.slotsNow`), a turret turning — which the snapshot adds to what each holds
while they last. A clip state, an idle and a death may name several clips, each with a weight (`Visuals.Pick`), one
drawn the same on every machine; idles draw another as one ends. A walk or a clip state may name the distance one play
covers, played at the rate that covers it at the thing's speed (`UnitView.speed`, `Locomotor.speedMoved`).

### Movers: steering, stepping aside, a locomotor whole

Movers on a gait steer along their route, and wheels slide onto an end they circle. A mover asked aside plans one
route, not one a frame. A mover's locomotor may be given whole (`MoveUpdate.setLocomotor`), keeping its way. A move
order is not stopped for a target the weapon picked, and a box whose turn waits is held, not stuck.

### A frame at a thousand things

The frame no longer copies the object list for every walk; a footprint's sine and cosine are worked out once as a thing
turns, not in every test; the snapshot sorts the lookers that show a player anything into squares of the ground by what
their reach covers, and asks each thing only of those — the same answers as `canSee`, one by one. The game says how
often a weapon with no target looks for one (`RtsSimulation.setTargetScanFrames`, the reference's
`MoodAttackCheckRate`), each thing on its own frame of the round.

### Harvesters, builders and factories

A harvester sent beside its depot or pile is beside it where its move ends. A `Construct` order the engine takes is
told to the builder's `OrderListener`s, so a worker drops its harvesting. A harvester may need a depot
(`NeedsDepot`): with none standing it keeps its load and waits by a thing of the kinds it names (`WaitBy`). A
factory may have several doors, a job going out by the one its reservation names (`ProductionReservation.door`),
and a module may hold one open (`holdDoorOpen`); it may give back the side's price at the moment of a cancel
(`RefundsPriceNow`). A holder may let passengers out along an exit path (`ExitStart`, `ExitEnd`), through its own
walls to free ground or its rally point.

### What a player sees, and of whom

A thing's fog range stands apart from its sight: a template's `FogRange` and a thing's own at run time
(`setFogRange`) clear the fog, its sight still what it looks for targets by; a site clears only over its footprint,
and a finished thing may be seen by every player within `SeenByAllWithin`. A passenger sees nothing unless its hold
lets it see out. A hidden thing's shot may be shown anyway, by the kind of thing or the weapon
(`setShownWhenHidden`, `ShownWhenHidden`), and its other shots kept from its allies too
(`setHiddenShotsToOwnerOnly`).

### Blasts, what went off, and weapons that touch

A blast reaches a thing's bounding sphere; `NOT_SIMILAR` and `SELF` read off what went off (`Shot.wentOffAs`) and
what made it (`GameObject.getProducer`, set by a factory); a contact weapon closes until it touches.

### What is in the way on the ground

`GameLogic.setObstacleRules`: the kinds of thing in the way (the reference's structures), the kinds never in it,
and how far over the ground a thing may stand and still be; a fence is in the way along its line alone
(`FenceWidth`, `FenceOffset`); a still thing turned or moved is laid again; a thing inside another is in nobody's.

### A thing drawn as another, or as nothing

`GameObject.drawAs(template, player)`: another template's look to every viewer, in that player's colours to those not
on its side (`UnitView.looksAs`, `wears`), faded through the change (`setDrawnOpacity`); the `Disguise` seam,
a thing passed off as none of a side's targets taken only by a forced attack. `UnitVisual.noShape`: a thing drawn as
nothing, and picked by nothing.

### Effects that ride, strips that rise, bones where they are drawn

`World.effect(name, thing, bone, offset)` plays a particle system riding a thing until `endEffect` stops it.
`World.strip(name, where, seconds, rise)` plays a strip of pictures (`Visuals.strip`) at a place, rising and fading.
`Bones.inWorld` reads a bone on any model a thing is drawn with, at a clip's last frame, turned with its turret,
matched without case.

### Sounds held to budgets, the camera's keys, and the mouse

A cue's `Limit` of how many play at once, and its priority within the game's budget of sounds at a place and flat
(`SoundBank.budget`). A `CameraFrame`'s turn-key and zoom-key speeds and the share the eye closes a frame
(`CameraAdjustSpeed`). The right button's scroll under either mouse, its pointer and its `floor`. The ground rule
told whether the player has ever seen the point (`SeenGroundOrder`); the moment that answers a click giving the
game's word (`Visuals.orderAnswer`), and how it is marked — the order mark, the thing flashed, or nothing
(`Visuals.wordMark`); a thing flashing as it is selected (`Visuals.selectionFlash`).

### Looks by words

A transition's keep group, its particle systems, and `waitFor`; a clip's slowest and fastest speed; a system at a
missing bone at the thing's place; a glow its own player alone sees (`Visuals.ownGlow`); a kept-dead thing drawn by
its words and health. A shadow under the picture its words choose, a picture hidden from its owner's enemies, one of
no size as large as its model (`UnitView.hostile`). Several marks by the health bar at once, each placed as the
reference places its own (`Visuals.MarkPlace`), a strip starting on a picture drawn at random. Debris that sounds
where it strikes, trails a system, plays clips, lands with a list, takes its thrower's colour, lies out its life from
rest and slides to a stop (`EffectList.Debris`). A laser's picture tiled between none and 50 times.

### The ground

A map may turn cells to be drawn cut along the other diagonal (`@Flipped`) and lay a cell's picture by its corners
(`@PictureCorners`), for the drawing alone. A game may burn marks into the ground (`DukeGame.markGround`), kept
whatever any player sees, and lay strips of pictures along it — roads (`DukeGame.layStrips`); every scorch lies on
the ground's rise and fall. Water (`Visuals.water`, `MapArea.river`), the ground lit by lights of its own
(`Visuals.groundLight`, `thingSuns`) and pictures multiplied over it (`Visuals.groundShade`,
`Duke3D.groundShades`). Trees that sway (`UnitVisual.sway`), topple under a crushing vehicle and sink away
(`ToppleUpdate`).

### Ground movers keep cells of their own

The grid keeps, per cell, the ground mover standing on it and the one going to it (`PathGrid.movers()`). Each mover
covers the reference's block (`Block`, `Pathfinder::getRadiusAndCenter`): a square of 1 to 5 cells from its bounding
circle, centred on a cell or on a corner. A move to a place takes the nearest block the mover may have and can walk
to, spiralling out over 400 cells as `adjustDestination` does. A block it may have has no stone, cliff or ally's goal
on it, and no still enemy it cannot drive over. It holds that block until it moves again, and it has arrived once the
rest of its route is shorter than its close-enough distance. Two still movers less than half a cell apart move apart
onto blocks of their own. A place out of its reach takes a block round the place on the place's own side, as the
reference's `checkForAdjust` does, and the mover goes as near as it can and says it stopped short. A route costs as the
reference's does: 10 a step, 14 a diagonal, and 4, 8 or 16 more for a
turn of 45, 90 or 135 degrees. A cell an ally stands still on costs 42 more, as does one an ally is passing within 10
cells of the start. A still enemy that cannot be crushed closes its cell.

### Movers give way instead of shoving

As the reference's `AIUpdate` settles it (`blockedBy`, `calculateMaxBlockedSpeed`, `hasHigherPathPriority`):
- Touching another ground mover, a mover is held only when it drives into it: the other within 45 degrees of its
  heading (34 if the other stands still), the two not drawing apart, and itself more than a cell from its goal.
- Held, it goes no faster than the other draws away. The limit falls 5% a frame while it is held and grows back 5%
  a frame after, from a fifth of its speed.
- Held two seconds, or at once behind one standing still while it already faces its way, it plans again round
  them, keeping its body clear of theirs. Planning round the same ones a second time without a step gained, it
  passes through them for two seconds, as the reference lets a blocked-and-stuck unit path through units.
- Of two held by each other, the one of lower path priority steps aside. A mover on wheels or treads held by one on
  legs has the one on legs step aside. Stepping aside is to the nearest block clear of the other's route, for up to
  ten seconds, or through movers where there is none.
- Legs pass legs, and a crusher is never held by what it may crush. A box never turns into another's footprint, and
  a mover brushes past one beside it rather than stopping. A route found through idle allies standing still asks
  them aside (`moveAllies`).

### Movers speed up, slow down and turn as their locomotors do

`MoveUpdate.Data`'s `Gait` is the reference's locomotor appearance.
- `LEGS` turn as they go, aim at their speed less the share of 45 degrees they are off, and ease to their least speed
  near the end.
- `TREADS` go at 0.6 of their speed off their way near a point, brake within `(v / 1.5) × (v / Braking)` of the end
  and slide onto it.
- `WHEELS` turn only while they roll, at a turning speed of a quarter of their speed or `MinTurnSpeed`, whichever
  is more; they slow more than 9 degrees off, and back up or turn in three points where `CanMoveBackwards`.
- Acceleration and braking have damaged values used below `damagedBelow` of the most health.
- `OTHER`, and any mover that names no gait, moves as things always moved.

### A group sent to one point

A `MoveTo` naming several units goes to the game's `GroupLayout` on the simulation thread; the same happens on every
machine. `GroupMove` is the reference's `AIGroup::groupMoveToPosition`:
- A player's click inside the group's bounding rectangle scaled by 0.5 gathers it: nearest first, each onto the
  nearest free block to the point.
- Otherwise each goes to the point plus its offset from the member nearest the point, cut to six times its size. It
  is pulled along the line toward the point onto the free block nearest it, and never onto a block whose walk from
  the point costs more than 1.4 × (|dx| + |dy|), which is one behind a wall.
- A group whose nearest member is 100 or more away walks one shared route, six cells wide. That happens when it is
  over 500 away, spread over 500, larger than 6 infantry or 4 vehicles, or its infantry all have a clear line to its
  middle member. Its infantry walk the route in 3 columns (5 from 16 of them) and end 22 apart across the last leg,
  each 22 behind the one before; a locomotor that moves in the middle or at the back ends 10 or 20 further back.
  Its vehicles do the same only on a route that bends more than six cells from its end: 2 columns walking, ending in
  3 columns 32 apart (2 columns 30 apart when fewer than 5).
Legs are the infantry, wheels and treads the vehicles. A mover walks a column's corners with `moveThrough`, holding
its end place from the start. `GroupMove`'s numbers are the reference's (`GroupMove.REFERENCE`), and a game may give its
own numbers or its own layout (`RtsSimulation.setGroupLayout`).

### A factory's units stand round its rally point

The leg to the rally point takes a block of its own like every move to a place. A unit made next is not stood on the
first, and the first keeps the rally point's own block: allies are asked aside only when a route actually crosses
them, and the line pulled straight goes round a still ally as the route did.

### A click on open ground gives a rally point only as the game says

The client decides a click on open ground in one place. The game's word comes first, where it has one. Otherwise the
click is one move for whatever selected can move. Otherwise, only in a game that names no ground orders, it is the
rally point of a lone building of the player's. Otherwise it is nothing, and the pointer shows `Deny` there.
`UnitView.mobile` says whether a thing can move. `DukeGame.namesGroundOrders()` says whether the game decides.

### A rally point shown while its building is selected

`ProductionUpdate.rallyLine()` is the reference's line (`W3DWaypointBuffer::drawWaypoints`): from the door's create
point, or the building's own position where it has no exit, through its natural rally point to the rally point. Where
the rally point lies behind the door, the line goes round the footprint's corners as the reference's own tests take it.
The snapshot carries these for the viewer's own things (`WorldSnapshot.rallies`). `Visuals.rally(RallyLook)` names the
flag, its clip and facing, and the node model; it also sets the line's width, colour and picture. While exactly one of
the player's buildings is selected, the flag stands on its rally point in his colour. Every selected building of his
with a rally point gets its line, added and drawn over everything, with a node at the natural rally point and each
corner. A game that names nothing gets the reference's 1.5-wide blue line and no models.

### A drag box takes the player's units

As the reference's `SelectionTranslator` has it, a box takes:
- the player's units, leaving his buildings out;
- his one building where it is all of his in the box, and nothing where there are more, the selection let go;
- with nothing of his, one other side's thing alone in the box.
An empty box keeps the selection. With the add key held, units are added to a selection of his units, and replace
any other. How far a press must move to be a box is the game's (`Visuals.dragDistance`, the reference's
`DragTolerance`, 25); it is 5 unless named.

### A health bar drawn as an RTS draws it

`UnitBarLook.plain(Plain)` is the reference's `Drawable::drawHealthBar`: an outline and the fill inside it, 3 and 1 in
the reference. It is shown over every thing, or only over the selected ones and the one under the pointer. Its width
is the thing's two radii added, kept between 20 and 150, times 2, at least 20, times a height the game names (232) over
the eye's height. Its point is the geometry's top plus 10, with 45% of the width to its left. Each bar's colours come
from the game's `BarColours` of the thing as the client sees it (`Visuals.barColours`). The reference's default runs
green to yellow to red, with the outline at half, and blue to cyan while a thing goes up or is disabled. A colour of
null means no bar for that thing. A thing's marks are drawn where its bar would be, shown or not.

### An armed button given up or used by the game

`Duke3D.giveUpAim()` gives up the button the game armed, as Escape does; its armer is told `GIVEN_UP`.
`Duke3D.useAim(place)` presses it there as a click would, `pressCommand(id, place, its facing, -1)`, as the reference's
radar presses the armed command at its point; the armer is told `USED`. Both work from any thread.

### A move the game gives, answered as a click is

`Duke3D.answerMove(place)` answers a move the game gave, such as a radar press, as the player's own click is answered:
the order mark, and where the game named one the move model. A lone structure selected gets no model.

### The pointer over the game's canvas

`Duke3D.canvasPointer(situation)` names the pointer shown while the pointer is over the game's own canvas; null hands
it back to the client. Over the world, the client's own pointer is shown either way. `DukeGame.getPointedAt()` is the
thing the window's pointer is on, or -1, whatever is selected, for a game's own canvas to say what lies under it.

### The player's camera, as the game frames it

`Visuals.cameraFrame(CameraFrame)` sets the player's camera — the reference's `W3DView` and its camera lines: the pitch
it keeps while the player holds it, its field of view across the whole window with the height following the world
region's shape (as `Set_Aspect_Ratio` keeps the horizontal half-width), its nearest, furthest and starting distances
along the line of sight, how far a wheel notch moves it, and the pan speed in world units a second whatever the zoom,
times the player's own `Duke3D.scrollSpeed(share)`. A middle drag turns the view by the frame's angle a pixel and a
middle click — under 5 pixels, within 5 of the reference's frames — puts it back as a reset does. A `GameCamera` pitch
left NaN keeps the player's. `Visuals.rightDrag(RightDrag)`, under `Mouse.LEFT_COMMANDS`, scrolls the view while the
right button is held — by the pointer's offset from where it went down, times the game's factors, the anchor dragged
to within a share of the window, the reference's `SCROLL_RMB` — and lets go of the selection, or gives up an armed
button, only for a click within the game's pixels, milliseconds and camera movement (`DragTolerance`,
`DragToleranceMS`, `DragTolerance3D`). Whenever the view scrolls the pointer is the scroll picture pointing the way.
Unframed, the camera is the client's own, as it was.

### What the view covers, and the view moved by the game

`DukeGame.viewRays()` is what the player's view covers as the client last drew it — the eye and the rays through the
four corners of the world's part of the window, in world units with z up — set every frame, readable from any thread,
for a radar of the game's own to outline as the reference's `W3DRadar::reconstructViewBox` does. `DukeGame.moveView(x,
y)` puts the player's view over a point from any thread, the reference's `TheTacticalView->lookAt`: at the client's
next frame, turned and as far back as it was, the camera staying the player's and his scrolling going on from there.

### A site put down with its order

`PlacementRules.siteAtOrder` puts a site down the moment its order is taken, as the reference's
`DozerAIUpdate::construct` does: at the start share of its health, awaiting its builder, seen, shot at and in the way,
while the builder drives to it. A builder that gives up leaves it standing with the money in it.

### Looks that pass between words

`UnitVisual.transition(fromWords, toWords, model, clip, mode, speed)` plays a clip once between two of a layer's looks —
the reference's `TransitionState`, a fence rising as a site appears and folding back when it is done — and a layer
drawing nothing in the new look is drawn until its way out has played. `particles(words, bone, system)` runs a
particle system at a bone while the words choose that look (`ParticleSysBone` per condition state: a scaffold's
sparks, a factory's steam). `layer(name).hungOn(bone)` draws a layer at a bone of the thing's body or of another
layer, following it (`AttachToBoneInAnotherModule`). A look is chosen once for each set of words a thing holds, where
it was weighed again every frame. `HitNumbers.NONE` throws no number off a thing hurt or healed, the flash and the
alert going on as before.

### Decks laid over the ground

`GameLogic.addDeck(four corners)` lays a floor over the ground at run time and gives its number — the reference's
bridge, classified as `PathfindLayer` classifies a layer's cells, walked at the height of the plane through its corners
with the ground kept under it. A thing is on the ground or on one deck (`GameObject.getFloor`), put on the one whose
height is nearest where it is placed, and gets on and off only at a deck's ends, as its route says; things are in each
other's way only on one floor. The ground under a deck lower than the clearance (`setDeckClearance`, the reference's
10) is closed; higher, units pass under while others drive over. `setDeckOpen` closes one — a bridge destroyed —
handing whatever is on it down to the ground and telling the game who (`onDeckClosed`); every route is planned again.
A click over a deck lands on it. Floors and closed decks are in the checksum and the save.

### A click picks what is drawn

The click and the pointer test each piece drawn now as the box round its own mesh, turned and placed as the piece
is — the reference's `RTS3DScene::castRay` — skipping pieces hidden now and pieces drawn see-through or added (a
muzzle flash, a headlight's beam), unless a thing has nothing else; the nearest hit along the ray wins.

### A click on the ground may carry the game's word

`DukeGame.groundOrder((selection, place) -> word)` is asked, as `contextOrder` is, where the pointer is on no thing —
the reference's `MSG_DO_SPECIAL_POWER_OVERRIDE_DESTINATION`, a beam or a gunship steered by any click. The snapshot
carries the word, the pointer shows it, and the click sends `GameOrder(word, selection, place)` instead of a move.

### Effects, debris and beams the simulation plays

`World.effect(name, place, facing)` and `effect(name, thing)` post an `EffectPlayed` — the reference's `FXList`
played from object creation lists and behaviours — which each client plays from that frame where it sees the point: the
moment of that name, or the effect list, effect or particle system; one on a thing rides it. `DukeGame.effect` does the
same from any thread. An effect list may throw `Debris`, the reference's `CreateDebris`: a model or one piece of it
flung up and out, spinning, falling (the reference's gravity, 1), bouncing with a share of its speed, fading at the end
of its life. `World.beam(look, from, to, width)`, `moveBeam` and `endBeam` make, move and end a beam the simulation
owns, carried in `WorldSnapshot.beams` to whoever sees an end and drawn with the game's `Laser` look — the reference's
`W3DLaserDraw` field for field: nested lines, additive, a scrolling tiled picture, an arc. All of it outside the
checksum.

### Things hidden, kept from some players, unselectable, and kept dead

`ObjectStatus.HIDDEN` keeps a thing from everyone while its modules run; a `Concealment` module keeps it from some
players — not seen, picked, targeted or caught by a blast, its shots left out of their moments, never from its own
side. Its look to the rest: `Visuals.seeThrough(word)` draws it to its own side and allies pulsing from its template's
faintest (`UnitVisual.seeThrough`) to whole, as `StealthUpdate` does, and blinks its blip; `Visuals.glow(word)` draws
it to the others as a glow in the reference's heat-vision colour instead of its model, and to its side as a light over
it (`neverGlows` for a mine). `UnitView.allied` tells the client which is which. `ObjectStatus.UNSELECTABLE` keeps a
thing out of every selection a while. A `KeepsDead` module keeps a dead thing in the world while its death plays out,
its death told at once, the reference's `SlowDeathBehavior`.

### Sight, protection and a blast's reach

`GameObject.setVisionRange` sets a thing's own sight; `GameLogic.setSharedSight` lets a game lend another side's sight
to a player (the reference's CIA Intelligence); `setTargetableFrom` keeps a thing out of every enemy's aim until a
frame. A `Weapon`'s `Affects` names whom its blast hurts — allies, enemies, neutrals, the firer, not its own kind, not
the air, the reference's `RadiusDamageAffects` — and `SecondaryDamage` within `SecondaryRadius` is its second ring.
`WeaponUpdate.refill(share)` refills its clips in part; an `AimOffset` on a target throws direct fire off it.

### A body, and a module, told more

`DamageListener` tells a thing's modules each blow and heal; a body may see the whole blow before it takes it; and its
damage scale multiplies what it takes after armour, but for the damage the game names unresistable. `Module.onCreated`
is called once a thing is made, before its first update. `OrderListener` tells a unit's modules the standard orders it
is given. `Locomotor.setSpeed` sets a mover's speed and turn in place.

### Production, prices and power while the game runs

`RtsPlayer.addPriceChange(kind, percent)` changes what a side pays for a kind of thing, the reference's
`CostModifierUpgrade`; `priceOf` is what is charged. `PowerModule.setBonus` changes a module's output while the game
runs. A `ProductionReservation` module has its say as a unit is queued and hears its job called off; jobs have ids.
`DukeGame.brings(rule)` names what a template leaves behind, for the match's art. A builder handed to another side
stops raising its site.

### Passengers, riders and bones

`ContainModule`'s `PassengersFire` lets passengers fire from inside, and its `RiderBone` stands them on top at a bone of
the carrier's model, firing and dying with it (`UnitView.ridesOn`). `ModelBones` and `Bones` give the simulation
where a model's named bones stand, as the client draws them, the same on every machine.

### How things are drawn by their words

`UnitVisual.groundPicture(words, picture, width, depth, fadeFrames)` lays a picture under a thing — a horde's ring, a
shadow — following it and fading with its words. `mark(words, frames, …)` plays a strip of pictures by its health bar,
the reference's Enthusiastic icon, and `tint(words, red, green, blue, easeFrames)` adds a colour to it, eased in and out.
`alongALine(first, middle, last, across, up)` draws a thing with a line (`GameObject.setSpan`) as its model's pieces
laid from end to end, the reference's bridges, fogged as the ground. `OrderMark.contextRing(colour)` answers an order
the game named on a thing with the attack's ring in that colour. A relief may split its cells along the other diagonal
(`@Relief(diagonal = ANTI)`).

### The host leaving is not the end

A network match goes on when the host's machine goes. Every guest listens from the start, and the host tells each
where the others listen before the first frame, so the order they fall back in is their seats, agreed by all: the
next living player takes over relaying and the others reconnect to it — the reference's packet router fallback.
Nothing is lost or run twice on the way. Every machine resends what it held for the frames still in play and says
`Resent`; only then does the new relay say the old one has left, from a frame past every order of its anybody held.
The match waits while it is found again, as it does for a slow player, and a machine that reaches nobody within five
seconds plays on alone, as in the reference. `LockstepGate` takes a `RelayFallback` for it, and `MultiplayerSession`
gives every gate one.

### A side handed to another player

`RtsSimulation.handOver(things, to)` hands things to another player — the reference's `transferAssetsFromThat`, for a
side that quits with a living ally or anything a game gives away — and `handOverAll(from, to, money)` a whole side,
with its money where asked (`RtsPlayer.handOver`, in neither book). Called on the simulation thread — from `onOrder`,
or `onPlayerLeft`, now told on the same frame everywhere — every machine hands over the same things on the same
frame. What the engine keeps for an owner follows each thing: a factory's queue and rally point, its power, its sight,
its experience. The client paints a thing handed over in its new owner's colour, and lets it go from the old owner's
selection.

### A site that rises, and the words it holds

`PlacementRules` may name `SiteWords`, the words a site holds while it goes up — the reference's
`AWAITING_CONSTRUCTION`, `PARTIALLY_CONSTRUCTED` and `ACTIVELY_BEING_CONSTRUCTED`: the first until a builder first
works on it, the second from then until it is finished, the third on the frames a builder works on it. A building
being sold holds the last two while it comes down. `UnitVisual.risesAsBuilt()` draws a thing rising out of the
ground as it is built and sinking as it is sold — the reference's `ADJUST_HEIGHT_BY_CONSTRUCTION_PERCENT` — from
`UnitView.built`, the simulation's own progress, so every machine shows the same height; `risesAsBuilt(height)`
sinks by the height the game names, the thing's own, as `W3DModelDraw::adjustTransformMtx` does, whatever its model.

### A factory's working words, and a thing drawn by several models

`ProductionUpdate.Data` may name `Words`: `busy` while anything is in the queue — the reference's
`ACTIVELY_CONSTRUCTING` — and `made` for `madeFrames` from a unit finished (`CONSTRUCTION_COMPLETE`), not started
again while it holds. `UnitVisual.layer(name)` draws another model with a thing — a factory's door, its crane, its
scaffold, the reference's second draw modules — a look of its own with the same means as the thing's: models by
words (`model(words, null)` hides it), pieces, clips by words, rising as built, size and facing. Each layer is chosen
by the thing's words on its own and painted in its owner's colour; picking and rings stay with the thing's own look.

### An order answered with the game's own model

`OrderMark.model(path, clip, frames)` answers a move, and an attack-move, with a model laid on the ground where the
order goes — the reference's `MoveHintName` — its clip played once from its first frame, gone after `frames`
thirtieths of a second. A new order from the same selection moves its mark rather than laying another. Those orders
alone, as there: with a model named, a rally point, a power's place and an order the game names get no mark, and a
lone building told to move gets none. `attackRing(false)` answers an attack on a thing with nothing, the pointer
having said it already, as the reference does.

### Text floated up from the world

`DukeGame.floatText(text, x, y, z, argb)` floats a short text up from a point — money earned there, a bounty — as the
reference's floating text does. It is an event (`TextFloated`, which the simulation's own code may post too), seen
only by a player whose view of the point is clear — or, where it says so, by the players it names (`shownTo`), or
by the owner of the thing it is about and whoever may see that thing (`about`, `DukeGame.floatTextAbout`), so a
hidden building's money is not floated to its enemies. The client draws it rising and fading as
`Visuals.floatingText(rise, hold, fade)` says, the reference's 1, 10 and 0.1 where the game says nothing.

### Harvesters told where to work

`HarvestUpdate.workAt(place)` sends a harvester to a pile to fetch from, or a depot of its side to deliver to — the
reference's preferred dock, one place, the last named — and it goes back there after every delivery, however far,
until told another or the place is gone. It loads only beside its pile and is paid only beside its depot (see what to
change). Any other order its player gives it (`OrderListener`) stops its work, its load kept, until the next
`workAt`, as the reference's truck goes idle.

### A hold shared by a side

`ContainModule`'s `SharedBy` names a network: every thing of a side whose hold names it holds one list of passengers
with one capacity — the reference's tunnel network. What gets in at any of them may get out at any of them; the
passengers live through the loss of any but the last, and die with that one — or, with `PassengersVanish`, leave the
world quietly (`GameObject.vanish`: no `ObjectDied`, no die module, no kill), as a collapsed network removes them. A
building of it that is sold leaves the network at once (`ContainModule.sold`). `RtsSimulation.sharedHold` reads the
list. A passenger comes out on the nearest clear ground outside its holder, tried round it from its front, or at the
`ExitBone` its model names.

### A module told it is taken off

`Module.onRemoved()` is called when a module is taken off its thing — an errand given up for a new order, a module
swapped for another — on the simulation thread, before the thing's modules next update, so it can take back what it
put on the thing, such as the words it set for its show.

### A game's own orders

`GameMessage.GameOrder(playerIndex, word, units, place, target, number)` is an order whose meaning is the game's,
such as a special power fired at a place or a science bought. It travels as every order does: posted with
`DukeGame.postCommand` from any thread, sent to every machine, applied on a frame boundary in the order given, and
written into a replay. The game hears it on the simulation thread through `DukeGame.onOrder`
(`RtsSimulation.onOrder`) and does what it means there. The engine never reads the word or the number. On the
wire it is `ORDER`, with the word percent-encoded so it may hold any character.

### Deaths heard, and a side's books

`DukeGame.onDied` (`GameLogic.onDied`) hears every death as it is reaped, on the simulation thread. It gets the
same `ObjectDied` the client's event carries, beside it rather than from it, with `killerPlayerIndex`: the side
whose blow it was, taken when the blow landed, so a kill is credited even when the killer is gone too. A thing
removed without dying, such as a sold building, is not heard. A side's books keep what it earned and what it
spent apart where its balance nets them (see what to change).

### The selection both ways

What the player selects reaches `DukeGame.getSelection()` whatever draws the HUD, so a game that draws its own
command bar hangs it off the selection as the client's bar does. `DukeGame.select(ids)` goes the other way, from
the game's own code on any thread: the client takes the pick up at its next frame, in the game's order, under the
rule a click follows (the player's own things, or one of someone else's alone).

### A factory's exit and door

`ProductionUpdate.Data` may name an `Exit` and a `Door`, the reference's production exits and factory doors. With an
exit, a unit is made at `CreatePoint` and walks first to `RallyPoint`. Both points are in the factory's own frame,
turned and placed with it. The unit is made facing the factory's way and walks straight out through the factory's
own walls (`Locomotor.leave`), then by a route to the rally point the player set, or back to the door's point. After
one leaves, the next waits `Delay` frames, except for the first `Burst`. A finished unit that may not leave yet waits,
complete, at the head of the queue.

A door opens when a unit is finished, and the unit is made the frame it is open. The door stays open for its time after
the last one left, and a unit finishing meanwhile leaves at once. Then it closes, and a unit finishing while it closes
has it open again. The factory holds the three words the game names (`DOOR_1_OPENING`, `DOOR_1_WAITING_OPEN`,
`DOOR_1_CLOSING`) for exactly the frames given. A factory that names neither lets its units out of its side as before.

### Clips chosen by the words a thing holds

`UnitVisual.clip(conditions, clip, mode, start, keepGroup)` plays a clip while the words a thing holds best fit
`conditions`, in place of its idle and walk. `ONCE` stays on its last frame, `ONCE_BACKWARDS` returns to its first,
`LOOP` and `LOOP_BACKWARDS` go round, and `HOLD` stays on one frame. It starts at `FIRST`, `LAST` or `RANDOM`. It
starts again when the choice changes, unless the two states share a keep group, when it carries on from the same
fraction. Its time comes from the game's frames, so every machine shows the same frame. Words given no clip play the
roles as before.

### The pointer says what a click would do

- `Visuals.pointer(situation, strip, frames, hotX, hotY, jiffies)` animates a pointer: pictures side by side, each
  shown for its sixtieths of a second.
- `Move` is open ground where the selection would walk.
- `Scroll-N` to `Scroll-NW` show whenever the view scrolls: the keys, the window's edges, the right button held.
- `DukeGame.contextOrder(rule)` lets the game name the order a click on a thing would give what is selected: `Enter`,
  `Dock`, `Repair`. `WorldSnapshot.contextOrder` carries it, the pointer shows that word's picture, and the click
  sends it as a `GameOrder` for `onOrder`.

A situation the game drew no picture for falls back: Move to Point, a word to Friend or Attack, a scroll to whatever is
under it.

### A power's picture on the ground

`Duke3D.aim(button, radius, pointer, decal, ended)` lays an `AimDecal` on the ground under the pointer while armed,
in place of the ring: a picture 2 × radius across, following the ground, its opacity throbbing between two values as
the reference's radius cursors do, and seen only by the player aiming.

### The reference's mouse

`Duke3D.mouse(Mouse.LEFT_COMMANDS)` is the reference's own mouse: a left click on one of the player's own things
selects it, and anywhere else, with something of the player's selected, is the order the right button gives by
default — a move, an attack, the context order. A right click lets the selection go. A left drag boxes either way,
and `Mouse.RIGHT_COMMANDS`, the default, is the mouse as it was.

### A model's pieces, by the words a thing holds

`UnitView.conditions` carries the words a thing holds to the client, which chooses its look by them with the
world's and its health's. `UnitVisual.pieces(words, hide, show)` hides and shows pieces of the model while the
words best fit, as the reference's `HideSubObject` and `ShowSubObject` per condition state do: sticky, a state
changing only what it names, and kept when the model is swapped for a damaged one. `fireBone`, `muzzleFlash` and
`recoilBone` take a set of words too, so an upgraded turret fires from its own muzzle.

### Model materials drawn as the file marks them

A glTF material with `extras.blend` set to `ADDITIVE` or `MULTIPLY` is drawn added to or multiplied with what is
behind it, as the reference's shaders draw a headlight's cone or a shadow decal. One glTF marks `BLEND` is
blended, and `MASK` is cut out at its `alphaCutoff`. The added, multiplied and blended ones write no depth and
are drawn in the transparent bucket.

### Treads that run, wheels that roll

`UnitVisual.treads(left, right, rate, driveFraction, pivotFraction)` and `UnitVisual.wheels(bones, multiplier,
front, steerDegrees)` are the reference's `W3DTankDraw` and `W3DTruckDraw`, worked out by the client from where a
thing stands in each new frame of the game, so nothing of them reaches the simulation. A tread's picture runs along
u at `rate` lengths a second: every tread with the vehicle when it drives faster than `driveFraction` of its
speed, the two sides opposite ways when it turns slower than `pivotFraction`, and not at all otherwise. The speed
is the fastest the client has seen the thing go. Treads are found by the start of their names, so `TREADSL` is
`TREADSL01`, `TREADSL02` and so on, and a tread both names match is neither side's. A wheel rolls `multiplier`
radians a unit travelled (one over its radius rolls it true) about the vehicle's own side, and the front ones steer
toward a turn.

### What a container holds, a sound's end, the map revealed

`ContainModule.getPassengers()` gives the ids of what rides inside, in the order they got in, and
`UnitView.passengers` carries the same list to the client. `Duke3D.sound(cue, ended)` tells the game on the
window's thread when what it played has played out: at once where nothing played, and at the next line's start
for a cue that cuts itself off. `DukeGame.revealMapTo(player)` reveals the whole map to one player for the rest
of the match, from code on the simulation thread (the reference's `MAP_REVEAL_ALL_PERM`). It is in the checksum
and the save, and `WorldSnapshot.revealed` opens the client's shroud for that view. `DukeGame.watch()` makes the
machine a watcher mid-match: nothing selected or ordered, everything seen, and the machine still in the
lock-step.

### Held in place

`ObjectStatus.HELD` (the reference's `DISABLED_HELD`): nothing moves the thing. A move order is taken and goes
nowhere, and a pursuit does not close in; a flyer hangs where it is. Its weapons still fire at whatever comes
into range. It is part of the checksum.

### What a side may build

An `Object` block may name `Prerequisites` (each entry one requirement, its templates separated by `|`: any one of
them, and every entry), `RequiredWords` (words the side must have been granted: sciences), `Buildability` (`YES`,
`NO`, `ONLY_BY_COMPUTER`, `IGNORING_PREREQUISITES`), and `MaxSimultaneous` with a `MaxSimultaneousLinkKey`
that things sharing a cap share. What counts toward a cap: things alive, sites included; factory queues; and
builders on their way. `RtsSimulation.canBuild(player, template)` answers, and `QueueProduction` and `Construct`
refuse what it refuses, at no cost. `grant(player, word)` gives a side a word, `setCap(linkKey, most)` caps a link
key for the match (a game's superweapon option), and `countsAs(rule)` is the game's own equivalence: a reskin
counting as the thing it reskins. `DukeGame.computer(player)` marks a computer side.

### Selling, attack-move, guard, evacuate

`GameMessage.Sell` puts a building up for sale. It is marked `SOLD` and stands in scaffold for
`SellRules.scaffoldFrames`, then comes down `percentPerFrame` a frame, from just under 100 to -50%, as the
reference runs a building's construction percent backwards. Its health is not touched. Then it is gone: not
destroyed, told through `StructureSold` and `DukeGame.onSold`, with `sellShare` of its cost refunded, or its
`RefundValue` where it names one. A building killed while it comes down pays nothing.

`AttackMove` walks to a place and fights whatever it meets on the way. `Guard` holds a place or keeps to a thing,
in one of three modes: `NORMAL`, `WITHOUT_PURSUIT`, or `FLYING_ONLY`, where only what flies is engaged. The radii,
the chase time and how often it looks are `GuardRules`. `Evacuate` empties a container and `ExitContainer` lets
one passenger out. Every one has its line in `CommandCodec`; the numbers are the game's, the reference's by
default.

### Words in a fight

`ActiveBody` may carry `ArmorSets`, each with the condition words it is for, and the best fit to the thing's words
is its armour. The weapon bonus table (`WeaponBonus`, `DukeGame.addWeaponBonuses`) has one line per word, kind
and multiplier. It raises damage, range, rate of fire (the clip's reload with it) and blast radius for every word
a thing holds, the lines adding up as the reference's `WeaponBonus::appendBonuses` adds them: `1 + Σ(multiplier −
1)`. A `Weapon` block may carry `Bonuses` of its own, which apply to that weapon alone and add up with the
table's. `ExperienceModule`'s `LevelHealthBonus` scales the most health as a rung is reached, by its bonus over
the last one's with the share kept, as `ActiveBody::onVeterancyLevelChanged` does. `ExperienceModule`'s `LevelWords` sets the word of the rung
a unit stands on and lets go of the others, so all three follow its rank. `BodyModule.setMaxHealth(most,
change)` changes the most a body can have: keeping the share, adding the difference, or leaving the health as it
is.

### Players talk during a match

`DukeGame.say(text, to)` sends a line to the players named. Each machine addressed hears it, the sender's
included, in order, through `onChat` and, on the window's thread, `Duke3D.onChat`. A line to a player who has
left goes nowhere. Chat is outside lock-step: no frame waits for it, it is not a command, and it has no part in
a replay or the checksum.

### Pictures the game makes

`Picture`: ARGB rows from the top, drawn by `Canvas.drawPicture` like a file's picture: stretched, modulated,
blended and clipped. A picture that has not changed is not uploaded again: a radar's layers and a minimap drawn
by the game.

### The world drawn in part of the window

`Duke3D.worldView(left, top, width, height)` sets the part of the window the world is drawn in, the whole window
by default. The camera keeps its vertical angle and takes the region's shape — or, with a `CameraFrame`'s field of
view, keeps its width across the window. Picking, the drag box, placing and the bars over units all work inside that
part; edge scroll is the window's own edges. Outside it the world takes no pointer and draws
only black, under the game's canvas. The change shows from the next frame, and the camera does not move.

### A button on the game's canvas aims as the bar's does

`Duke3D.aim(button, ended)` arms the client's aim from game code. For a place, the ghost follows the cursor,
green or red by `aimFits`, turned by a drag. For a thing, the next click on one is the target. The click where it
fits is `pressCommand(id, place, facing, target)`. A right click, Escape, or arming another gives it up, and
`ended` hears `AimOutcome.USED` or `GIVEN_UP`. Another form adds a circle of a radius round the cursor and a
pointer the game names.

### Music in turn

`Duke3D.playlist(tracks)` plays the named cues' tracks once each, in turn, and starts again from the first after
the last: the reference's music list (`AudioManager::nextTrackName`). The same list asked for again changes
nothing, and a cue with no file is passed over. `music(track)` replaces the list, and null or an empty list is
silence.

### A factory says what came out of it, and a site says when it is done

`ProductionListener.onProduced(unit)` on a factory's own modules, `ConstructionListener.onConstructed(builder,
building)` on the building's the frame `UNDER_CONSTRUCTION` clears, and the same two for a game's code:
`DukeGame.onProduced` and `onConstructed` (or `RtsSimulation`'s). On the simulation thread, in the order things
happen. `ProductionUpdate.getEntries()` lists the queue, units and research, in order.

### Research in a factory's queue

An `Upgrade` may take `Frames` to research and be `PLAYER` (side-wide, and every thing the side makes later gets
it) or `OBJECT` (the researcher alone). `ProductionUpdate.Data.researches` names what a building researches;
`GameMessage.QueueResearch` puts one in the queue beside the units, paid for when accepted, and
`CancelProduction(index)` takes any entry out with its money. `UpgradeListener` and `UpgradeCompleted` say when it
is done; `CommandButton.progress` shades a button while its entry is under way.

### A thing hurt, as a moment

`ObjectHurt` — who, how much after armour, the damage type, the blow's point on the victim nearest the attacker,
and who dealt it — posted by `BodyModule` for every blow that does harm. The client plays
`hurt.<template>.<type>.<major|minor>` (`Visuals.hurt`, the line between the two a game's rule), falling back as
every moment's name does.

### A thing drawn at its own height, pitched and rolled

`GameObject` keeps a pitch, a roll and whether it keeps its own height; `UnitView` carries them with its `z`, and
the client draws a thing there — on the ground where it follows the ground, at its own height where it says so.

### Moving through the air

`FlyUpdate` is a locomotor for what flies, hovering or winged: a height it climbs to at its rate and holds, its
speed, acceleration, braking and turn rate, and for a winged one a least speed it circles at rather than stopping —
`ObjectStatus.AIRBORNE` while aloft. `Locomotor` has `moveTo`, `stop`, `isMoving`,
`stoppedShort` and `flies`, and `GameObject.getLocomotor()` finds whichever a thing has, so an order, a factory's
rally point and a pursuit treat a flyer as they treat a walker. Nothing aloft blocks the ground.

### Pathfinding a game can afford

A frame's path searches are held to a budget of cells — the reference's `PATHFIND_CELLS_PER_FRAME`, 5000,
`GameLogic.setPathfindBudget` — a search started only while the frame is under it and run to its end once
started; a mover refused waits its turn. `getCellsExaminedLastFrame()` says what a frame cost. The grid keeps its
connected `Zones`, recomputed when its shape changes: a goal in another zone is known to be out of reach at once,
and the search goes straight for the nearest cell of the mover's own zone; `standingNextTo` asks the zones instead
of searching. Eighty units chasing each other across walls cost 0.7 ms a frame.

### A canvas a game draws on, and the input under it

`Canvas`: pictures (a file or a part of an atlas, held a quarter turn or not, modulated by a colour, blended by
alpha, added, laid solid or in grey), filled and outlined rectangles, triangles, lines with a gradient, a clip
rectangle, and text in a `Canvas.Font` — a system font or a font file, a pixel height, bold, an average width it
is condensed to as Windows condenses a face, and a wide face for code points from 256 up. Clipped exactly, the
picture with its quad; drawn in call order over the world and the client's HUD by the game's `Painter`, every
frame, told the screen's size. `CanvasInput` sees the raw input first — pointer, buttons with double clicks,
wheel, keys with repeats, typed code points — and what it takes goes no further. `Duke3D.of(game,
visuals).canvas(painter).input(input)`.

`Shell.drawnByTheGame()` hides every menu and all of the client's HUD and opens on the game's front end.
`Duke3D.startMatch(match)` plays a match the game built from its own setup — a fresh `DukeGame` each time, a
match being played once — and `frontEnd()` ends it and goes back. A game with its own lobby hosts and joins with
`MultiplayerSession`, whose settings reach the guests whole, and attaches the session with
`DukeGame.multiplayer(session)`; `DukeGame.observe()` is a seat that watches.

### A sound the game plays itself, and how loud each kind is

`Duke3D.sound(cue)` plays a cue now and flat, on its own channel, with the cue's other rules kept; a name the bank
does not have plays nothing and is logged once. `cueVolume(cue, multiplier)` holds until changed, and
`volume(channel, v)` is the game's volume for a channel, multiplied with the player's own, as the reference
multiplies its script and system volumes. From any thread.

### A world behind the front end

`Duke3D.backdrop(recipe)` runs a match behind the front end — made fresh each time the front end is shown,
watched, the canvas over it, torn down when a match starts; `DukeGame.randomSeed(seed)` makes it play the same way
every time. `DukeGame.camera()` is the camera as the game drives it, from its own code on the simulation thread,
stepped once a logic frame: `moveTo(x, y, frames)` in a straight line at an even pace keeping pitch and zoom,
`lookToward(x, y)` to end the move facing a point, `angle`, `pitch`, `zoom`, `current()`, and `release()` to give
it back; while the game has it, `WorldSnapshot.camera` carries it and the player's controls wait.
`Duke3D.music(track)` plays a track by its cue, the old one fading out over two seconds.

`Duke3D.holdBackdrop(true)` keeps the backdrop from being made: its recipe is not asked and nothing of it is read,
so the game's movies play alone, as the reference plays its logo and trailer before loading its shell map. Let go,
it is made as before; asked before launch, the hold is there from the first frame. `onBackdropLoading(percent)`
hears its load as `onLoading` hears a match's, 0 to 100. The 100 comes once a frame of it has run, or when there
is none to be had. `DukeGame.placesEverythingAtSetup()` says a match places at setup everything it will ever draw,
so `templatesThisMatchCanDraw` plans from what stands in it with no skirmish map chosen. A shell map then reads its
own art rather than every look the game registered.

### A movie

`Duke3D.playMovie(movie, ended)`: a `Movie` is a zip of pictures in order, a rate and a sound, stretched over the
window or into a rectangle, under the canvas. Read ahead on a thread of its own; the sound keeps the time; the game
is told when the last picture's time is up; `holdingItsLastFrame()` stays on it until `stopMovie()`.

### Loading, drawn and told

A match is built on a thread of its own while the window draws. `Duke3D.onLoading(percent)` hears 0 to 100, rising,
each figure once, the canvas painted after every one — building the match the first 40, as `DukeGame.boot(progress)`
says its steps, reading the art the rest. `holdMatchStart(true)` keeps a loaded match at 100, not a frame of it
stepped, until `releaseMatchStart()`. In a network game every machine's figure reaches the others:
`DukeGame.onPeerLoadProgress`.

### A spot beside a thing that a mover can actually reach

`World.standingNextTo` worked out a spot on the straight line, and on a cliff the line ends on rock: the
harvester was sent there, found no route, stood with its goal still set, and flickered between "sent" and
"arrived" so its wait at the depot never finished. Now the spot is one the mover can reach — the straight one
where it can, else the reachable cell beside the thing nearest to it — and `Pathfinder.findPathOrNearest`
takes a mover sent somewhere it cannot get to as near as it can: `Path.reachesGoal()` says which,
`MoveUpdate.stoppedShort()` that it has given up short. On a real map's cliff-side depot: nothing banked in
two minutes before, 2400 after.

### A shot in flight lands the way an instant one does

A `ProjectileLauncher` is handed a `Shot` — who fired it and for which side, which `Weapon` from which slot,
and the final damage — so a unit with a gun beside a missile launches only the missile. `WeaponUpdate.land(world,
shot, victim, where, from)` does what an instant hit does from the hand-over on, as the same code: the direct
hit if the victim is still alive, the blast round `where`, the kill experience to the shooter if it is still
there, and `ShotLanded` — new, and posted for instant hits too, at the middle of what was hit. A victim of
`null` is a shell on open ground: the blast only.

### A death knows how it came

`DeathType` is an open vocabulary like `DamageType` (the engine names `NORMAL`); a weapon deals one —
`DeathType = EXPLODED` — and a blow carries it with the killer: `BodyModule.damage(amount, type, Death)`. The
body keeps the blow that killed it (`getDeath()`), `DieModule.onDie(Death)` is told, and `ObjectDied` carries
both. Running a thing over is new: `CrushUpdate` on what crushes and `Crushable` on what is crushed, the
reference's levels and `SquishCollide`'s rule, dealing `CRUSH` and the `CRUSHED` death. The client plays
`died.<template>.<type>` (lower case), which falls back to `died.<template>` for its sound and its look, and
`UnitVisual.die(type, clip)` gives a death its own fall.

### An effect list, and where the world's moments play

`core.content.EffectList` is the reference's `FXList`: entries played together — `ParticleSystem` (count, offset
turned with the thing, a ring's radius, height or the ground's, a delay replacing the system's own, rotations,
orient to, attach to, ricochet, the caller's radius), `Sound`, `LightPulse`, `Shake` (six strengths),
`Scorch`, `Tracer`, and `AtBone` for another list at a model's bones. `Visuals.effectLists(...)` hands them
over, and a list may be named wherever an effect may. `fired.<weapon>` now plays at the fire bone of the slot
that fired (`UnitVisual.fireBone`, numbered per barrel and taken in turn), whose `muzzleFlash` piece shows on
that frame only and whose `recoilBone` kicks back and settles; with no bone, at the thing's middle, or at the
target for a contact weapon. `landed.<weapon>` is new, at the middle of what was hit or where a shell came
down, turned along the shot; `died.<template>` plays at the thing's own height, turned with it. For that,
`WeaponFired` says its `slot`, whether it is a `contact` weapon, and its blast `radius`.

### The client's own controls, on the keys the game says

`Hotkeys.controls(KeyMap)`: every control of the client's on keys the game chooses, with Ctrl, Shift and Alt,
or on none — pan, turn, zoom and reset the camera, stop, scatter, the held force-attack, queue and
add-to-selection keys, select all (leaving out the kinds the game names), all of a kind, the same type on
screen and — twice — everywhere, next and previous, the base, the latest alert, the menu, the command bar,
chat (`Hotkeys.onChat`), a screenshot, pause, fullscreen. Control groups (`groupsOnDigits()`: Ctrl makes,
the digit selects and twice goes there, Shift adds, Alt goes) and camera bookmarks (`bookmarksOnFunctionKeys`)
are the player's own and never the simulation's. The digits build only while nothing else is on them. Force
attack reaches neutral things; a friend and the ground, and queued waypoints, are not yet.

### What a weapon may be fired at

`WeaponUpdate.Data.targets` names the classes a weapon may be fired at — `Targets = [GROUND, AIRBORNE_VEHICLE]`
— and a game gives the world its `TargetRule`s, `RtsSimulation.setTargetRules(...)`: the kinds a thing must
have (any one), whether it must be in the air (`ObjectStatus.AIRBORNE`, which a game sets while its aircraft
are aloft), and the classes it then has, the first line that matches deciding. Acquiring, keeping and taking
an order all ask `canFireAt`; an order to attack what nothing can hit is refused, and the pointer says so —
`DukeGame.setPointedAt(id)` out, `WorldSnapshot.attackable` back. A weapon that names none fires at anything,
as before. In the RTS this was measured in, 47 of 363 weapons can hit aircraft and 27 nothing on the ground.

### A weapon's clip

`ClipSize` (0 = none), `ClipReloadFrames`, `AutoReload` (yes) and `ReloadFramesMax` — `ReloadFrames` stays the
delay between shots, drawn up to the max from the simulation's own random numbers. The weapon says
`getStatus()` (`READY`, `BETWEEN_SHOTS`, `RELOADING`, `OUT`) and `getRounds()`, and `refill()` fills it. Both
waits are divided by the unit's `RateOfFireModifier`s and floored. A clip of three with 0.1 s and 1.0 s fires
at 0, 0.1, 0.2, then 1.2, 1.3, 1.4.

### More than one weapon, and sets of them

`Weapon` blocks, handed over with `addWeapons`, linked by name from `WeaponSlot`s in `WeaponSet`s:
`WeaponUpdate.Data.weaponSets`. The set is the one whose words the unit has — `GameObject.setCondition(word)`
— chosen by the rule conditional models use, now `core.thing.Conditions`. The slot is chosen per target as
the reference's `chooseBestWeaponForTarget` does: preferred-against kinds win outright; else the ready one
that deals most after armour (`BodyModule.estimateDamage`); ties to the lower slot. Each weapon keeps its clip
across a swap. `WeaponFired.weapon` says which fired. A block with no sets is the one weapon it always was.

### The simulation's own random numbers

There were none. `World.random()` is a `LogicRandom` — SplitMix64, a `long` of state — seeded by
`GameLogic.setRandomSeed` (`DEFAULT_RANDOM_SEED` otherwise), reset with the world and saved with it.

### A harvester waits at the depot

`HarvestUpdate.Data` gains `FramesAtDepot` (the money arrives at the end of them), and `FramesPerUnit` with
`UnitOfLoad` — a unit an act, one act more than it has units, a pile that runs out ending the wait early. Four
boxes with 1.0 s at the pile and 0.4 s at the depot stand 5.0 s and 0.4 s. Left out, as before.

### What an RTS makes a sound for

`fired.<weapon>`, `selected.<template>`, `ordered.<order>.<template>`, `moving.<template>`,
`<word>.<template>` for each `WhenHurt` word as health first falls below it, and `ambient.<template>` — a loop
that follows its thing and swaps to `ambient.<template>.<word>` while hurt. A cue may be heard by its
`OWNER` only, and may `interrupt` the last of itself; `Sound` blocks say both. `arrow_fired` is still played
for a nameless weapon where a game names nothing under `fired`.

### Particle systems

`ParticleSystem` blocks — the reference game's model, field for field — run a frame at a time at 30 a second
from the client's own random numbers and are drawn as squares facing the camera or lying flat, or as a streak.
Slave systems, systems riding each particle, and a budget by priority. A game hands them over with
`Visuals.particleSystems(...)`, and names one wherever it would name an effect; `died.<template>` and
`fired.<weapon>` take a look through `Visuals.moment`.

### Placing things turned, and building beside them

A `CommandButton` has a `facing` its ghost is drawn at; pressing on the ground and dragging turns it along the
drag, and the thing stays where the press went down. A builder already beside its own site raises it without
moving; box against box is now measured exactly; and a slow-turning vehicle reaches a point just behind it.

### A second overlay

`@Overlay` and `@Fade` may each mark more than one component; the n-th of each go together, and each layer is
drawn over the ones before it by `OverlayOrder` rather than by the camera's distance. A map with one pair
draws as before.

### Building in the world

A building is placed, not produced — and there was no order that put a thing somewhere.

| | |
|---|---|
| `GameMessage.Construct(player, builder, template, place, facing)` | the builder walks there; a site rises the frame it arrives; whole a build time later |
| `GameMessage.CancelConstruction(player, site)` | the share the game says comes back; the site is gone |
| `ObjectStatus.UNDER_CONSTRUCTION` | SAGE's status: the site is the real building, owned, seen, shootable — and inert but for what builds it |
| `UpdateModule.runsWhileUnderConstruction()` | the one guard, in `GameObject.updateModules`, rather than one in every module |
| `rts.construction.Placement` | off the map, too near the edge, on rock, too steep, in the way — the simulation's answer, only ever shown by a client |
| `rts.construction.PlacementRules` | the game's numbers: how steep, how near the edge, the refund, the health a site rises at |
| `RtsSimulation.fits(...)` | the same question, for a client to show |

The money goes when the order is **accepted** — the frame it is applied, on every machine at once. A place
refused costs nothing. A builder sent elsewhere, stopped, or unable to get there gives its errand up with
the money back in full. A site knocked down gives back nothing and leaves nothing. Health grows by being
added, so a site shot as it goes up is finished hurt. Two runs of the same orders end on the same checksum.

### A command button may ask for a place

`CommandButton.aim` — `NOW`, `GROUND`, `UNIT`. Pressing one that aims arms the cursor; the next click is the
place or the thing; a right click or Escape thinks better of it. The press comes back as a `CommandPress`
(id, selection, place, target) — **`onCommandPressed` now takes one**, where it took an id and a selection.
While a `GROUND` button is armed, its `ghost` — a template, or a model's path — is drawn at the cursor, green
or red by the game's `aimFits`, asked on the simulation thread through `DukeGame.setAim` and carried back in
`WorldSnapshot.aimFits`. A click on red is not sent.

### Ground that blends

`@Overlay` rows lay a second picture from the palette over a cell, and `@Fade` rows name the shape it fades in
by — `.` for none, or one of sixteen hex digits: from a side, a corner's triangle, each reversed. The masks
are the engine's, drawn as vertex alpha over four triangles a cell meeting at its middle, which makes every
shape exact; blended after the opaque ground in any order, because a cell has one overlay at most. A map
with no fade rows builds none of it.

Fixed on the way: 0.5.0 cut the painted ground along the other diagonal from the one `HeightMap` — what is
walked — cuts along, so on a slope the ground drawn and the ground walked differed. They agree now.

### The binder works out what a record is once

`Binder` asked reflection the same questions for every block — a record's components, their generic types,
the constructor — and looked up every scalar type's `of(String)` by throwing twice when it had none. Both are
now kept per class in a `ClassValue`. Measured on 2400 blocks of real templates, parse and bind together:
**~580 ms → ~60 ms** warm, 1180 → 210 cold. Every record, every error message and every order are what they
were.

### House colour

`Visuals.houseColour(prefix)` names the meshes that take their owner's colour — `HOUSECOLOR01` and the like,
which RTS art already marks by name. The client multiplies the owner's colour (`game.getColor`) over the
mesh's own colour and picture, ambient included, so the shading painted into it survives. Painted when a
unit arrives and again when its model is swapped for a condition. The engine names no prefix; a game that
names none is drawn as before.

### The sun belongs to the world

`Visuals.sunlight(...)` may now be said after launch, when a map is chosen, and it lights the next world
built. It used to be read once when the application was made, so every match was lit by one sun. A game
that sets it once before launch sees no difference.

### A match reads what it can draw

`DukeGame.boot()` assembles the world without stepping a frame, and `templatesThisMatchCanDraw()` reads off
it what stands there and everything those can produce, through `ProductionUpdate`. The art plan is that set
when a match was chosen — measured: 876 models (70 MB) down to the 63 (3 MB) the match can ever draw — and
everything the game registered when none was, as before. Sound cues made for a template (`died.Rifleman`)
follow it. Warming is a time budget of half a frame rather than one model a frame. A look's models for its
conditions are now planned and warmed too.

### A command bar

There was no way to hand the client a set of orders. A dungeon's `HeroPanel` reads its skills out of a
line of text, which works because the thing selected never changes; an RTS selects a barracks and then a
tank and wants a different set each time — so nothing could be built, trained or ordered except from the
keyboard.

| | |
|---|---|
| `CommandButton` | a picture, a word, a key, and whether it may be pressed — plus the id sent back |
| `WorldSnapshot.commands` | **new component**: the buttons for the current selection |
| `DukeGame.commandBar(fn)` | asked once a frame, **on the simulation thread**, so it may read live state |
| `DukeGame.setSelection(ids)` | the window reports what it has; one-way, thread-safe |
| `DukeGame.onCommandPressed(fn)` | the button's id and what it was about |
| `client3d` `CommandBar` | draws the grid and answers a click |

**Worked out where the state lives.** The selection goes out now and the buttons come back in the *next*
snapshot, computed on the simulation thread — so asking "can he afford this, is the power on, what does
this building train" reads live objects safely, and only the answer crosses.

**The engine knows what none of the buttons mean.** Training a rifleman, casting a spell and calling an
airstrike are one thing from here; a press is the game's own word, handed back.

**The key on a button presses it** — after the game's own letters (`Hotkeys`) and its key map (`KeyMap`),
which come first.

A button that cannot be pressed keeps its place and is drawn dim: a bar whose buttons come and go as
money does is a bar nobody can learn. `skirmish` answers it — select a barracks and it offers what it
trains, priced — which is what proves it is a seam rather than one game's shape.

### A game names its own kinds of damage

`DamageType` was an enum of five whose own javadoc called it "a representative subset" — and a combat
table cannot be a subset. It is now a word, interned, exactly as `Kind` already was.

```
Armor = [SMALL_ARMS = 1.0, ARMOR_PIERCING = 0.1, POISON = 0.0]
DamageType = SMALL_ARMS
```

Nothing is registered first: the `Binder` makes one out of the word in the block, because that is how it
reads any type with a static `of(String)`. A file naming a type no armour lists loads — which is what
"unlisted is 1.0" already meant. The five constants read exactly as they did; what went is `values()`,
since an open set has no list of all of it.

Identity equality, so a lookup on every landed shot costs what the enum cost. `Armor` and
`ActiveBody.Data` now keep their multipliers in the order the block wrote them rather than a hash's,
because the key hashes by identity and that is settled per run of the JVM.

### A map is chosen by its picture

`MapPackage.previewResource()` names the picture beside a map's own file the way a resource loader wants
it — `maps/crypt/preview.png` — rather than as a `Path`, which is no use for a map shipped inside a jar.
`MapPackages.shipped` is what tells it the folder, so neither spells `maps/` in code, and a map read off
the machine names none. `DukeGame.mapPictures(...)` carries them by map name, and the skirmish menu draws
one beside the lit row — which `StoneMenu` has been able to do all along.

### A template may name a model for the state its thing is in `Drawn` named one, so a thing looked
the same however hurt it was and whatever world it stood in.

```
Object
  Name  = Barracks
  Model = models/barracks.glb
  Models = [DAMAGED = models/barracks_d.glb, "DAMAGED SNOW" = models/barracks_ds.glb]
  WhenHurt = [DAMAGED = 0.5, RUBBLE = 0.1]
End
```

| | |
|---|---|
| `Drawn.models()` | **new**, default `Map.of()`: a model per set of conditions, keyed by the words that must all hold, separated by spaces |
| `Drawn.whenHurt()` | **new**, default `Map.of()`: below what share of its health each condition holds |
| `Visuals.world(String...)` | what is true of the whole world — weather, the hour, the season — said once when the map is loaded |
| `Visuals.UnitVisual.modelFor(health, world)` | the matching, as a pure function |
| `RtsTemplate` | carries both, so an `Object` block uses this without a record of its own |

**A condition is a word and nothing else.** The engine defines none of them and knows what none of them
mean: `SNOW`, `TORCHLIT`, `HARVESTED` are all alike to it.

**The rule.** A candidate fits when every word of it holds; among those that fit, the one with the most
words wins, so `DAMAGED SNOW` beats `SNOW` beats the plain model. A tie goes to the sorted words, never
to iteration order — two machines with one snapshot must draw one building.

**How deep a threshold is counts for nothing.** `RUBBLE` alone does not beat `DAMAGED`; a game that
wants the wreck to win writes `"DAMAGED RUBBLE"`, which is the same rule the world's conditions use
rather than a second one about health.

**Nothing of it reaches the simulation.** The choosing happens in the client, downstream of the
snapshot, so a machine drawing snow and one drawing summer are still playing the same game.

**A template that names no second model pays nothing** — not a lookup, not a set — and is drawn exactly
as it was.

The 3D client swaps the model where the thing stands: place and facing live on its node, so a child is
exchanged and neither moves. The bar height and the animation controls are read off the new body, and
the clip that was playing carries over by name where the new model has one.

## 0.5.0

**A map that says what its ground is painted with is now drawn with it.** `Painted` and `@Paint`
shipped in 0.4.1 and nothing answered them: the 3D client drew one flat coloured `Quad` whatever the
map said. It now lays one mesh per palette entry over the map's relief.

| | |
|---|---|
| `Painted.coverage()` | **new**, defaulting to `Map.of()`: how many cells one copy of a picture spans, by palette key. A key it does not name covers one cell. |
| `client3d` `GroundPaint` | reads the `@Paint` rows and the palette, and reports what is wrong with them |
| `client3d` `Surfaces` | how a ground material is made, from a colour and a picture |

**A palette value is used exactly as written.** No folder is put in front of it, no suffix taken off:
where a game keeps its art is that game's arrangement, and a path invented in the engine is a path
that game cannot move. The one thing read into it is whether it begins with `#`, which makes it a
colour — `#3A5F2B`, or `#FC0` — so a game that ships no textures gets painted ground too.

**How much ground one picture covers comes from the map.** Texture coordinates run across the world
divided by that, not 0..1 inside each cell — which is the difference between ground and a
chequerboard, since a picture laid per cell shows the whole of itself in every one and its own edges
draw the grid. Per palette entry, because one game's road repeats every two cells and its grass every
ten.

**A kit beats paint.** A map with both is drawn from its `Tileset` floor models; the dungeon's look is
unchanged. Paint is for the other kind of map — an outdoor field with no floor models at all.

**Nothing of it reaches the simulation.** Paint is look: no pathfinding, no cover, no speed.

**Not in it:** blending where two pictures meet. Seams are hard edges today.

Also fixed: `MapTerrain.rows` now calls `setAccessible`, as the `Binder` already did, so a map record
that is not `public` is read rather than throwing.

## 0.4.1

**Fixed: a quoted value in a `Map` kept its quotes.** `Properties = [uniqueID = "Crusader 1701"]` bound
`"Crusader 1701"` — quotes and all — where every other quoted value in the format loses them.

The reader hands a map's entry over whole, because to it `uniqueID = "…"` is one value with a quote in
the middle; the entry becomes two halves only once the `Binder` splits it at the `=`, and the `Binder`
was not finishing the job. It does now, for the key as well as the value, using the same `unquote` the
reader uses — which moved to `DukeText` so the rule is written once.

A value that opens with a quote and does not close on one is trailing text, which was already an error
inside a list and is now one here: `'X': nothing may follow a quoted value, '"a" b'`.

Anything that has a `Map<String, String>` read from data is affected — Generals' `Properties`,
`Defaults` and `Palette` among them. No file changes; re-read them and the quotes are gone.

## 0.4.0

**Core can ask four more things of a map.** All four are additions: a map record that compiled against
0.3.0 compiles against this unchanged, and answers the new questions by implementing what it has.

| Question | Core supplies | A game supplies |
|---|---|---|
| What is a cell painted with? | `@Paint` on the rows, `Painted.palette()` | rows one character a cell, and what each character names |
| Where is the water? | `MapArea`, `Zoned.areas()` | its own `Area` record, implementing `MapArea` |
| Who are the sides? | `MapSide`, `Sided.sides()` | its own `Side` record |
| What stands there before the first frame? | `MapThing`, `Furnished.things()` | its own `Thing` record |

The three that answer with more than a number answer with **interfaces**, not records core hands out, so
a block keeps the word it was written with — a game's `record Area(…) implements MapArea` needs no change
to its data files. It is the bargain `ThingTemplate` already strikes with `Solid` and `Sighted`.

`MapTerrain.rows(map, Paint.class, "paint")` reads the paint rows; it already read any mark of that kind,
so `@Paint` needed no new engine code.

Across the ground, cells; up it, steps. `MapThing.x()`/`y()` are cells, `z()` is steps, `facing()` is
degrees, and world units appear only in `Scaled.cellSize()`.

**Nothing in core consumes any of it.** Water in the pathfinder and paint in the renderer are their own
jobs; this release is about being able to ask.

**Breaking, for the example game only:** `skirmish`'s `Battlefield.Placed` is now
`(String template, float x, float y, float facing)` and implements `MapThing` — it was
`(String kind, int x, int y)`. `skirmish` is not published, so nothing on Maven Central changes shape. A
map file is unaffected: `OreNode 9 7` reads as it did.

## 0.3.0

**Two breaking changes to the `.duke` syntax, both the same correction.** The rule the format is
built on is that a block *is* its record and every line in it names one of that record's components.
Two things stood outside that rule, and now neither does.

### A map is a list of its entries, not a block of them

A map used to be written as a block named after its component, each line an entry:

```
ActiveBody
  MaxHealth = 480
  Armor                 ; before
    FLAME = 0.5
    SNIPER = 2.0
  End
End
```

`FLAME` is not a component of anything, so that block broke the rule. A map is a field now, written
the way every other list is:

```
ActiveBody
  MaxHealth = 480
  Armor = [FLAME = 0.5, SNIPER = 2.0]     ; after
End
```

Where an entry's value holds more than a line does, it is a block opened by the key it belongs to —
which is how a `Map<String, Piece>` became writable at all:

```
Pieces = [
  Minimap = Piece
    Texture = ui/panel/minimap.png
    Inset = 16
  End,
  Portrait = Piece
    Texture = ui/panel/portrait.png
  End
]
```

The reader tells the two apart by shape alone: a bare word with a body under it is no list of
values, because that one carries the comma that holds its entries apart.

**To migrate:** a map block becomes one line. The old form is now an error that names the component
and prints the line to write in its place, so `./gradlew build` finds every one of them for you.
`Binder.map(Block, Type)` is gone from the API.

### A list of blocks separates its entries with a comma

A list of values was written `[a, b]` and a list of blocks was written with nothing between them, so
one `[ … ]` had two rules. `End` followed by a word was two entries and `End` followed by `]` was
one, and nothing on the page said which — the reader had to count.

```
Modules = [
  ActiveBody
    MaxHealth = 480
  End,                  ; new: required between entries
  MoveUpdate
    Speed = 10
  End                   ; optional after the last, as in [a, b,]
]
```

**To migrate:** run [docs/plan/2026-09-22-commas.js](docs/plan/2026-09-22-commas.js) over your data
files. It is textual on purpose — the new parser rejects the old form, so it cannot be used to read
what is being migrated — and it needs only the indentation these files already keep:

```
node docs/plan/2026-09-22-commas.js $(find src/main/resources -name '*.duke')
```

It prints what it changed and touches nothing it did not have to. A missing comma is an error that
names the block it belongs before, so the build finds whatever the script missed.

## 0.2.0

The first published release: `core`, `rts`, `game`, `client3d`, `kit` and the `bom`, on Maven
Central under `uz.duke-engine`.
