# Gecko Display Diagnostics 0.3.0

Read-only diagnostic utility for Amlogic Android display pipelines.

## 0.3.0
- Adds a native DRM probe for driver version and read-only DRM capabilities.
- Enumerates DRM resources, connectors, encoders, universal planes, plane pixel formats and object properties when permitted.
- Inspects connector properties, including Writeback-related properties and readable format blobs.
- Opens DRM nodes with O_RDONLY only.
- Does not perform modesetting, framebuffer creation, plane assignment, atomic commits, sysfs writes, root, Accessibility, MediaProjection, hidden SurfaceFlinger APIs or vendor HAL calls.
- The Universal Planes client capability is requested only on this probe's file descriptor to make plane enumeration possible; it does not change display hardware state.

## Build
Android Gradle Plugin 8.7.3, Gradle 8.9, JDK 17, Android SDK 35, NDK 27.2.12479018, CMake 3.22.1.

The native probe uses Linux DRM information ioctls. Some queries may be denied by the vendor driver or SELinux. An unavailable query is reported rather than treated as proof that the hardware feature is absent.

## Safety
This tool is diagnostic only. It never writes sysfs nodes and never issues DRM modeset, plane configuration, framebuffer, or atomic commit requests.
