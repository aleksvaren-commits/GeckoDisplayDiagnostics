# Gecko Display Diagnostics 0.4.0

Read-only diagnostic utility for Amlogic Android display pipelines.

## 0.4.0
- Retains the 0.3.0 native DRM information probe and universal-plane enumeration.
- Adds a read-only snapshot of DRM debugfs state, clients, framebuffer listings and device names where exposed by the kernel.
- Adds a read-only inventory of Writeback connector sysfs attributes.
- Adds a focused inventory of Amlogic video/display scaler, axis, crop, PIP and blend interfaces.
- Does not write sysfs, configure planes, create framebuffers, perform modesetting, issue atomic commits or capture display output.
- Debugfs visibility is kernel- and SELinux-dependent. An unavailable file is not proof that the corresponding feature is absent.

## Build
Android Gradle Plugin 8.7.3, Gradle 8.9, JDK 17, Android SDK 35, NDK 27.2.12479018, CMake 3.22.1.

## Safety
Diagnostic-only. All new probes are read-only. No display state is changed.
