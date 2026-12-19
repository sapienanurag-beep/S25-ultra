# LUMA Camera — Android source project

Target: Samsung Galaxy S25 Ultra. Milestone: 0.1 prototype.

Includes a native Camera2 rear-camera preview and still capture, OpenGL ES live colour treatment, Natural / Soft / Vivid profiles, and JPEG post-processing saved to Pictures/LUMA. No Internet permission, accounts, analytics or cloud upload.

Known limitations: default rear camera only; JPEG orientation is fixed at 90 degrees; first-pass SDR global colour transform; preview and still transforms are not yet calibrated to match; requires physical S25 Ultra testing. No RAW, Ultra HDR, portrait segmentation, flash UI or manual exposure controls.

The workflow in .github/workflows/android-build.yml builds a debug APK on pushes to main or by manual dispatch. The APK is uploaded as the LUMA-Camera-debug-apk workflow artifact.
