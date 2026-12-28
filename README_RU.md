# Gecko Display Diagnostics 0.5.0

Read-only diagnostic utility for Amlogic Android display pipelines.

## 0.4.0
- Retains the 0.3.0 native DRM information probe and universal-plane enumeration.
- Adds a read-only snapshot of DRM debugfs state, clients, framebuffer listings and device names where exposed by the kernel.
- Adds a read-only inventory of Writeback connector sysfs attributes.
- Adds a focused inventory of Amlogic video/display scaler, axis, crop, PIP and blend interfaces.
- Does not write sysfs, configure planes, create framebuffers, perform modesetting, issue atomic commits or capture display output.
- Debugfs visibility is kernel- and SELinux-dependent. An unavailable file is not proof that the corresponding feature is absent.

## 0.5.0\n- Adds a safe public-API SurfaceView candidate-layer experiment: a 640×360 buffer displayed in a 1280×720 view.\n- Captures read-only DRM/HWC state and DRM clients before and while the SurfaceView is visible, plus a control snapshot after hiding it.\n- Does not issue DRM modeset/plane-assignment ioctls, write sysfs, request DRM master, or capture the system display. A SurfaceView is only a candidate for hardware overlay; actual HWC/plane assignment must be verified from the device snapshot.\n\n## Build
Android Gradle Plugin 8.7.3, Gradle 8.9, JDK 17, Android SDK 35, NDK 27.2.12479018, CMake 3.22.1.

## Safety
Diagnostic-only. All new probes are read-only. No display state is changed.
