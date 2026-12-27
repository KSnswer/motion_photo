#   Motion Photo Maker for windows

### Aim
This tool is made to convert video clips into Android/Google compatible **Motion Photo**(a single '.jpg' file with an embeded '.mo4' clip and XMP metadata)
Besides, I wish to greet Happy Birthday to **Bae in NMIXX**.
### Features
- **Drag & Drop Video Input:** Drop '.mp4', '.mov' '.mkv' '.avi' or 'webm' to the previes window.
- **Interactive Frame Selecting:** Scrub through the video timeline to select the cover frame.
- **2-Second Clip Trimming:** Automatically trims and encodes a fast-start H.264 '.mp4' clip around the selected timestamp.
- **Pure-Java XMP Injection:** Embeds Google 'GCamera' and 'Container:Directory'

## Requirements 
- **Java 21** or above
- **Maven**

## How to Run
1. Open the project in IntelliJ IDEA (or run `mvn clean compile`).
2. Run `CatMemeApplication.java`.
3. Drag a video file into the window, pick your cover frame using the slider, and click **Create Motion Photo**.

