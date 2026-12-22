# Known weak spots in ring placement

State as of 2026-12-22. The owner called the fit "not perfect, but good enough", so nothing here is urgent.

The app now puts the ring on the left hand. All measurements below were made earlier, when it used the right hand, and have not been repeated on a left hand. Sides are given by neighbouring finger, so they apply to either hand.

The numbers come from up to 11 phone screenshots of one person's right hand, mostly the back of the hand, against a plain wall. The size was tuned on those same poses, so expect new poses to be somewhat worse. The final build was checked by redrawing the ring on those screenshots, not by measuring it live.

## How placement works now

| What | Where | How |
|---|---|---|
| Size | `RingTracker.track` | `FINGER_RADIUS_METERS` (0.0071) × pixels per metre |
| Pixels per metre | `RingTracker.pixelsPerMeter` | 2D length of the 12 finger bones in the image, divided by the 2D length of the same bones in MediaPipe's world landmarks |
| Position | `POSITION_ALONG_BONE` (0.68) | Fraction of the way from landmark 13 (knuckle) to 14 (middle joint) |
| Roll | `RingTracker.faceCamera` | Hand roll, eased towards the camera |
| Hiding behind fingers | `HandShape` | Depth-only cylinders; every bone except the ring finger's is pushed back by `SETBACK` (1.3 radii) |

## Weak spots

### 1. Fingers pressed together: ring sits too far towards the little finger

- **Measured:** about 13 px too far towards the little finger in the one such pose captured, where the finger was about 54 px wide. The other five poses measured averaged 0.5 px.
- **Cause:** the tracker puts the ring finger's landmarks off-centre in this pose. The ring follows them correctly.
- **Next step:** find the finger's real left and right edges in the camera frame, along the line across the finger at the ring's position, and centre the ring between them. The upright bitmap is available in `HandAnalyzer`. Smooth the result, limit how far it can move the ring, and fall back to the landmarks when the edges are unclear. With closed fingers the edge is a thin dark line between two areas of skin, so a skin/background test is not enough.

### 2. Hand very close to the camera: ring too narrow

- **Measured:** about 25% too narrow in the closest pose (radius 42 px, finger half-width 56 px).
- **Cause:** not confirmed. Perspective is the likely one: the model assumes one scale for the whole hand.
- **Next step:** capture several close poses first, since there is only one. Then try a correction based on hand size in the frame, or use the edge width from weak spot 1. Check that normal distances do not get worse.

### 3. Other people's hands: ring may look loose or tight

- **Cause:** `FINGER_RADIUS_METERS` is one constant tuned to one hand.
- **Next step:** measure the width from finger edges, or add a size control or short calibration.

### 4. Ring may show through a finger that is only slightly in front

- **Status:** a possible side effect, not observed. `SETBACK` went from 0.3 to 1.3 because the middle finger was wrongly hiding the end of the ring next to it, which made the ring look as if it leaned towards the little finger. No captured pose had a finger clearly crossing in front of the ring.
- **Next step:** capture a finger crossing the ring. If the ring shows through, lower `SETBACK` and check that the end next to the middle finger is not cut off again.

## Already tried, did not work

- **Sizing from knuckle spacing:** 31% average width error, against 7% now. World depth is unreliable when the back of the hand faces the camera.
- **Taking the larger of the depth-based and visible knuckle spacing:** this was the version with the 31% error.
- **Shifting the ring sideways by hand roll:** error only went from 0.18 to 0.17 radii on held-out poses.
- **Matching screenshots to logs by timestamp alone:** too imprecise to judge the fit.
- **Finding finger edges automatically in screenshots that already show the ring:** the drawn ring corrupts the result.

## How to measure a change

1. In a temporary debug build, draw the raw landmarks, the smoothed ring-finger joints and the ring centre on screen. Log the landmarks, world landmarks and pose for each frame.
2. Take screenshots with a loop running on the phone, saving to its storage, then pull them all at once. Streaming each one over Wi-Fi is much slower.
3. Match each screenshot to its log entry by finding the frame whose landmarks line up with the drawn dots.
4. Rotate each ring finger upright, read off its left and right edges by eye, and compare them with the ring's extent.
5. Replay the logged landmarks through `RingTracker` to compare settings without the phone. Also check jitter with the hand still: about 0.19 px now, 0.81 px unfiltered.
6. Remove the overlay and logging, and delete the screenshots from the phone.
