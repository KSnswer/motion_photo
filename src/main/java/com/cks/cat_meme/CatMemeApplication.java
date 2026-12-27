package com.cks.cat_meme;
import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.plaf.basic.BasicSliderUI;
import java.awt.*;
import java.awt.datatransfer.DataFlavor;
import java.awt.event.*;
import java.io.File;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

public class CatMemeApplication {
    // Path to the WebP image file
    public static List<String> droppedPaths = new ArrayList<>();
    public static int sequence = -1;
    public static void main(String[] args) {
        // Scan for plugins and read the WebP image
        ImageIO.scanForPlugins();
        SwingUtilities.invokeLater(()-> new CatMemeApplication().showImage());
    }

    private void showImage() {
        JFrame frame = new JFrame("WebP Image Viewer");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setupUi(frame);

        previewLabel.setTransferHandler(new ImageFileTransfer((droppedPaths,sequence)-> {
            System.out.println("Dropped file: " + droppedPaths);
            // your custom logic here
            File output = new File("C:/Users/USER/Desktop/ttday.jpg");
            File videoPath = new File(droppedPaths.getFirst());
            onVideoDropped(videoPath);
        }));
        frame.pack();
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);

    }
    private File currentVideo;
    private JLabel previewLabel;
    private JLabel timeLabel;
    private JSlider timeSlider;
    private JButton exportButton;

    private void setupUi(JFrame frame) {
        // 1. Center: Drop zone & frame preview
        previewLabel = new JLabel("Drag & drop an MP4 video here", SwingConstants.CENTER);
        previewLabel.setPreferredSize(new Dimension(600, 480));
        frame.add(previewLabel, BorderLayout.CENTER);

        // 2. Bottom: Slider, timestamp readout, and Export button
        JPanel controls = new JPanel(new BorderLayout(8, 8));
        timeSlider = new JSlider(0, 1000, 0);
        timeSlider.setEnabled(false);
        Image loadedThumb = null;
        try (var is = CatMemeApplication.class.getResourceAsStream("/chick_2632961.png")){
            if (is!=null){
                BufferedImage buf = ImageIO.read(is);
                loadedThumb = buf.getScaledInstance(24,24, Image.SCALE_SMOOTH);
            }else{
                System.out.println("Resource not found:/chick_2632961.png");
            }
        }catch (Exception e){
            e.printStackTrace();
        }

        final Image thumbIcon = loadedThumb;
        timeSlider.setUI(new BasicSliderUI(timeSlider) {
            @Override
            protected Dimension getThumbSize() {
                return new Dimension(30, 30);
            }

            @Override
            public void paintThumb(Graphics g) {
                if (thumbIcon != null) {
                    g.drawImage(thumbIcon, thumbRect.x, thumbRect.y, timeSlider);
                } else {
                    super.paintThumb(g); // Draws normal slider handle if file path is wrong
                }
            }
        });

        timeLabel = new JLabel("0.00 s");
        exportButton = new JButton("Create Motion Photo");
        exportButton.setEnabled(false);

        controls.add(timeSlider, BorderLayout.CENTER);
        controls.add(timeLabel, BorderLayout.EAST);
        controls.add(exportButton, BorderLayout.SOUTH);
        frame.add(controls, BorderLayout.SOUTH);

        // 3. Update preview when slider moves
        timeSlider.addChangeListener(e -> {
            int ms = timeSlider.getValue();
            timeLabel.setText(String.format("%.2f s", ms / 1000.0));

            // Only decode the frame once the user releases the mouse (prevents lag)
            if (!timeSlider.getValueIsAdjusting() && currentVideo != null) {
                updatePreviewAsync(currentVideo, (ms / 1000));
            }
        });

        // 4. Export Motion Photo using the slider's chosen timestamp
        exportButton.addActionListener(e -> {
            if (currentVideo != null) {
                exportMotionPhoto(currentVideo, timeSlider.getValue());
            }
        });
    }

    private void onVideoDropped(File videoFile) {
        this.currentVideo = videoFile;
        new SwingWorker<Long, Void>() {
            @Override
            protected Long doInBackground() throws Exception {
                return live_photo.getVideoDuration(videoFile);
            }

            @Override
            protected void done() {
                try {
                    long durationMs = get();
                    timeSlider.setMaximum((int) durationMs);
                    timeSlider.setValue(0);
                    timeSlider.setEnabled(true);
                    exportButton.setEnabled(true);
                    updatePreviewAsync(videoFile, 0);
                } catch (Exception ex) {
                    ex.printStackTrace();
                }
            }
        }.execute();
    }

    private void updatePreviewAsync(File videoFile, long timestampMs) {
        new SwingWorker<ImageIcon, Void>() {
            @Override
            protected ImageIcon doInBackground() throws Exception {
                BufferedImage raw = live_photo.extractFrame(videoFile, timestampMs);
                // Scale image to fit previewLabel while keeping aspect ratio
                int w = previewLabel.getWidth() > 0 ? previewLabel.getWidth() : 600;
                int h = previewLabel.getHeight() > 0 ? previewLabel.getHeight() : 480;
                double scale = Math.min((double) w / raw.getWidth(), (double) h / raw.getHeight());
                Image scaled = raw.getScaledInstance(
                        (int) (raw.getWidth() * scale),
                        (int) (raw.getHeight() * scale),
                        Image.SCALE_SMOOTH
                );
                return new ImageIcon(scaled);
            }

            @Override
            protected void done() {
                try {
                    previewLabel.setText(null);
                    previewLabel.setIcon(get());
                } catch (Exception ex) {
                    ex.printStackTrace();
                }
            }
        }.execute();
    }

    private void exportMotionPhoto(File videoPath, long timestampMs) {
        try {
            File rawCover = File.createTempFile("raw_cover_", ".jpg");
            File tempTaggedJpg = File.createTempFile("tagged_cover_", ".jpg");
            File trimmedMp4 = File.createTempFile("trimmed_1s",".mp4");

            long clipStartMs = Math.max(0L, timestampMs - 500L);
            live_photo.trimVideoClip(videoPath, trimmedMp4, clipStartMs, 1500L);
            // 1. Save the exact frame selected on the slider
            BufferedImage frame = live_photo.extractFrameMs(videoPath, timestampMs);
            javax.imageio.ImageIO.write(frame, "jpg", rawCover);

            // 2. Inject XMP with matching microsecond timestamp
            long videoLength = trimmedMp4.length();
            long cover_offset = Math.max(0L,(timestampMs - clipStartMs)*1000L);
            live_photo.addMotionPhotoXmp(rawCover, tempTaggedJpg, videoLength, cover_offset);
            File parentDir = videoPath.getParentFile();
            if (parentDir == null){
                parentDir = new File(System.getProperty("user.home"), "Desktop");
            }
            File finalMotionPhoto = new File(parentDir, "motion_photo.jpg");
            // 3. Pack final Motion Photo & clean up temp files
            live_photo.packMotionPhoto(tempTaggedJpg, trimmedMp4, finalMotionPhoto);
            rawCover.delete();
            tempTaggedJpg.delete();
            trimmedMp4.delete();

            JOptionPane.showMessageDialog(null, "Saved Motion Photo at " + (timestampMs / 1000.0) + "s!");
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }

        static class ImageFileTransfer extends TransferHandler {

            private final BiConsumer<List<String>, Integer> onFileDropped;

            public ImageFileTransfer(BiConsumer<List<String> , Integer> onFileDropped) {

                this.onFileDropped = onFileDropped;
            }
            @Override
            public boolean canImport(TransferSupport support){
                return support.isDataFlavorSupported(DataFlavor.javaFileListFlavor);
            }

            @Override
            public boolean importData(TransferSupport support) {
                try {
                    java.util.List<File> files =
                            (java.util.List<File>) support.getTransferable()
                                    .getTransferData(DataFlavor.javaFileListFlavor);

                    File file = files.getFirst(); // first dropped file

                    if (!isSupportedMedia(file)) {
                        JOptionPane.showMessageDialog(null, "Not a supported image or video file!");
                        return false;
                    }

                    droppedPaths.add(file.getAbsolutePath());
                    sequence++;
                    System.out.println("File is imported");
                    // Call your callback instead of displaying the image
                    onFileDropped.accept(droppedPaths, sequence);
                    return true;
                } catch (Exception e) {
                    e.printStackTrace();
                    return false;
                }
            }

            private boolean isSupportedMedia(File file) {
                String name = file.getName().toLowerCase();
                // Accept common video formats
                if (name.endsWith(".mp4") || name.endsWith(".mov") || name.endsWith(".mkv")
                        || name.endsWith(".avi") || name.endsWith(".webm")) {
                    return true;
                }
                // Otherwise check if it's a valid image
                try {
                    return ImageIO.read(file) != null;
                } catch (Exception e) {
                    return false;
                }
            }
}       }