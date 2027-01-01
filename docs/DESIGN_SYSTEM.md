# Design system
- Accent `#72D8DF` identifies focus and active actions. `#8FA8FF` is a secondary illustration color. Playback freshness uses `#48D597` with text. `#F5B85B` signals recovery.
- Background `#080A0F`, elevated surfaces `#10141D` and controls `#171D28` sit behind white `#F8FAFC` and secondary `#A1AABD` type. The night option dims interaction surfaces.
- The original crescent-and-lens mark and vector launcher banner are in Android resources. Both languages use the Android system typeface with Hebrew fallback.
- Screen layouts use 37–40 dp horizontal safe margins and larger type for titles and camera names. Live video preserves aspect ratio initially. A compact icon dock appears over the bottom edge and hides after five seconds by default.
- Focus uses a 2 dp cyan border, dark teal fill and a short optional scale transition. Rely on text plus color for errors and visible focus. The RTL UI maintains physical directions for camera movement.

The first visual refinement featured a single camera in a full-width card, refined the dock and restored immersive layout on window focus. The second refinement changed settings to full-width focus targets, verified Hebrew copy and right-to-left placement, and adjusted welcome line wrapping at 16:9. The original demo scene remains labeled even in a synthetic PiP window.

Sound alerts use a steady 4 dp red frame and a white label on a dark red badge. Both sit inside the floating camera window while PiP is active.

The custom camera window sits in the upper-right corner and reserves its
top edge for connection and listening status. Its D-pad menu is restricted
to the window and returns focus to the TV app after a selection or timeout.

The movement panel replaces the ordinary dock while active. It displays physical arrow directions in the same order for English and Hebrew and briefly highlights the pressed direction. Back or the visible Done action restores the previous movement control's focus.
