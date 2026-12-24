# Known weak spots in ring placement

State as of 2026-12-24. The owner called the fit "pretty much good enough", so nothing here is urgent.

The numbers come from 82 camera frames of one person's left hand, from four recordings on a Pixel 8 Pro with the back camera, with finger edges read off by eye. The settings were tuned on those same frames, so expect new hands and rooms to be somewhat worse. The final settings were checked on the recordings, not measured live.

## How placement works now

| What | Where | How |
|---|---|---|
| Expected size | `RingTracker.expectedRadius` | From the palm's length and breadth in the image (`FINGER_TO_PALM`, `PALM_BREADTH_WEIGHT`) |
| Expected visible width | `RingTracker.visibleWidth` | Shrinks to half as the palm looks narrower (side-on hand) |
| Width and sideways position | `FingerEdges` | Finds the finger's two edges in the camera frame, starting from the expected size. Falls back to the expected size and the landmarks when the edges are unclear |
| Position along the finger | `POSITION_ALONG_BONE` (0.68) | Fraction of the way from landmark 13 (knuckle) to 14 (middle joint) |
| Snugness | `SNUGNESS` (0.95) | Ring sits 5% inside the measured finger edge |
| Height along the finger | `BAND_HALF_WIDTH` in `Meshes.kt` | Follows the expected size, not the visible width. `Shaders.kt` repeats this number |
| Depth | `RingTracker.pixelsPerMeter` | Scales world landmark depth to pixels; no longer used for size |
| Roll | `RingTracker.faceCamera` | Hand roll, eased towards the camera |
| Hiding behind fingers | `HandShape` | Depth-only cylinders; every bone except the ring finger's is pushed back by `SETBACK` (1.3 radii) |

## Weak spots

### 1. Hand side-on: ring can be off-centre or the wrong width

- **Measured:** average error 15% in width and 31% in sideways position, relative to the visible part of the finger. Other poses average 5% and 9%.
- **Cause:** neighbouring fingers cover part of the ring finger, and the edges between them are faint. The ring is narrowed to the visible part instead of being hidden by the finger in front.
- **Next step:** keep the ring full size and let the neighbouring finger hide its end, by lowering `SETBACK` as the hand rolls. The centre then has to come from the one real edge that is visible.

### 2. Ring may pinch or jump while the hand turns

- **Measured:** in the version before the last change, width was steady in most frames with occasional jumps. Not measured again since.
- **Next step:** tune `fitFilter` in `RingTracker`.

### 3. Other people's hands: ring may look loose or tight

- **Cause:** the starting size comes from one person's finger-to-palm ratio. Edge detection corrects it, but only when the edges are clear.
- **Next step:** try other hands, skin tones and lighting before changing anything.

### 4. Ring may show through a finger that is only slightly in front

- **Status:** a possible side effect, not observed. `SETBACK` went from 0.3 to 1.3 because the middle finger was wrongly hiding the end of the ring next to it, which made the ring look as if it leaned towards the little finger. No captured pose had a finger clearly crossing in front of the ring.
- **Next step:** capture a finger crossing the ring. If the ring shows through, lower `SETBACK` and check that the end next to the middle finger is not cut off again.

## Already tried, did not work

- **Any size based on MediaPipe's world landmarks:** the 3D hand changes size with the angle. The old formula averaged 21% width error and drew the ring about 25% too narrow on palm views. Eight variants, including perspective solves, averaged 16% or worse.
- **Narrowing the ring by world-landmark hand roll:** shrank the ring in half-turned poses where the whole finger was visible.
- **Sizing from knuckle spacing:** 31% average width error, against 7% now. World depth is unreliable when the back of the hand faces the camera.
- **Taking the larger of the depth-based and visible knuckle spacing:** this was the version with the 31% error.
- **Shifting the ring sideways by hand roll:** error only went from 0.18 to 0.17 radii on held-out poses.
- **Matching screenshots to logs by timestamp alone:** too imprecise to judge the fit.
- **Finding finger edges automatically in screenshots that already show the ring:** the drawn ring corrupts the result.

## How to measure a change

1. In a temporary debug build, have `HandAnalyzer` save the clean camera frame (no ring drawn) about every 400 ms, and log landmarks, world landmarks and pose for every frame, to the app's external files folder.
2. Record all poses: flat with fingers spread and together, side-on, palm, tilted, curled, close and far. Then pull the folder with `adb pull`. Restarting the app must not erase a recording that has not been pulled.
3. Rotate each ring finger upright around the logged ring centre, enlarge it, and read off its left and right edges by eye.
4. Replay the saved frames offline to compare settings without the phone. Check side-on and other poses separately, since a fix for one can break the other.
5. Remove the recorder, and delete the frames from the phone.
