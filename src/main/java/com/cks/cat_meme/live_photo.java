package com.cks.cat_meme;
import org.bytedeco.ffmpeg.global.avutil;
import org.bytedeco.javacv.FFmpegFrameGrabber;
import org.bytedeco.javacv.Frame;
import org.bytedeco.javacv.Java2DFrameConverter;
import java.awt.*;
import java.io.File;
import java.io.FileOutputStream;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import org.apache.commons.imaging.formats.jpeg.xmp.JpegXmpRewriter;
import org.bytedeco.ffmpeg.global.avcodec;
import org.bytedeco.javacv.FFmpegFrameRecorder;


public class live_photo {

    public static long getVideoDuration(File videoFile) throws Exception{
        try(FFmpegFrameGrabber grabber = new FFmpegFrameGrabber(videoFile)){
            grabber.start();
            //getLength in time returns duration in microseconds(-6)
            return Math.max(1L, grabber.getLengthInTime() / 1000);
        }
    }

    public static void trimVideoClip(File sourceVideo, File trimmedMp4, long startMs, long durationMs) throws Exception {
        try (FFmpegFrameGrabber grabber = new FFmpegFrameGrabber(sourceVideo)) {
            grabber.start();

            long startUs = Math.max(0L, startMs * 1000L);
            long endUs = startUs + (durationMs * 1000L);

            // Clamp so we don't go past the end of short videos
            long totalUs = grabber.getLengthInTime();
            if (totalUs > 0 && endUs > totalUs) {
                endUs = totalUs;
                startUs = Math.max(0L, endUs - (durationMs * 1000L));
            }

            grabber.setTimestamp(Math.max(0L,startUs-500_000L));

            try (FFmpegFrameRecorder recorder = new FFmpegFrameRecorder(
                    trimmedMp4,
                    grabber.getImageWidth(),
                    grabber.getImageHeight(),
                    0)) {

                recorder.setFormat("mp4");
                recorder.setVideoCodec(avcodec.AV_CODEC_ID_H264);
                recorder.setPixelFormat(avutil.AV_PIX_FMT_YUV420P);
                recorder.setFrameRate(grabber.getFrameRate() > 0 ? grabber.getFrameRate() : 30.0);
                recorder.setVideoBitrate(grabber.getVideoBitrate() > 0 ? grabber.getVideoBitrate() : 2_000_000);
                recorder.setGopSize(15);
                recorder.setOption("movflags", "+faststart"); // Ensures smooth playback inside Motion Photos
                recorder.start();

                Frame frame;
                while ((frame = grabber.grabImage()) != null) {
                    long currentUs = grabber.getTimestamp();
                    if (currentUs < startUs) {
                        continue;
                    }
                    if (currentUs > endUs) {
                        break;
                    }
                    // Reset timestamps relative to 0 for the trimmed 1s clip
                    recorder.record(frame);
                }

                recorder.stop();
            }
        }
    }

    public static BufferedImage extractFrameMs(File videoFile, long timestampMs) throws Exception{
        try (FFmpegFrameGrabber grabber = new FFmpegFrameGrabber(videoFile)) {
            grabber.start();
            //set to the exact frame where the slide bar place
            grabber.setTimestamp(Math.max(0L, timestampMs * 1000L));
            Frame frame = grabber.grabImage();
            if (frame == null || frame.image == null){
                throw new IllegalStateException("No frame found at" + timestampMs + "ms");
            }
            try (Java2DFrameConverter converter = new Java2DFrameConverter()){
                BufferedImage img = converter.convert(frame);
                BufferedImage copy = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_RGB);
                Graphics2D g = copy.createGraphics();
                g.drawImage(img, 0, 0, null);
                g.dispose();
                return copy;
            }
        }
    }


    public static BufferedImage extractFrame(File videoFile, double seconds) throws Exception {
        return extractFrameMs(videoFile, Math.round(seconds * 1000.0));
    }

    public static void addMotionPhotoXmp(File jpgFile, File taggedJpg, long videoByteLength, long timestamp) throws Exception {
        // Google Motion Photo XMP tags
        String xmpXml = """
            <x:xmpmeta xmlns:x="adobe:ns:meta/">
              <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
                <rdf:Description rdf:about=""
                    xmlns:GCamera="http://ns.google.com/photos/1.0/camera/"
                    xmlns:Container="http://ns.google.com/photos/1.0/container/"
                    xmlns:Item="http://ns.google.com/photos/1.0/container/item/"
                    GCamera:MotionPhoto="1"
                    GCamera:MotionPhotoVersion="1"
                    GCamera:MotionPhotoPresentationTimestampUs="%d"
                    GCamera:MicroVideo="1"
                    GCamera:MicroVideoPresentationTimestampUs="%d">
                  <Container:Directory>
                    <rdf:Seq>
                      <rdf:li rdf:parseType="Resource">
                        <Container:Item
                            Item:Mime="image/jpeg"
                            Item:Semantic="Primary"
                            Item:Length="0"
                            Item:Padding="0"/>
                      </rdf:li>
                      <rdf:li rdf:parseType="Resource">
                        <Container:Item
                            Item:Mime="video/mp4"
                            Item:Semantic="MotionPhoto"
                            Item:Length="%d"
                            Item:Padding="0"/>
                      </rdf:li>
                    </rdf:Seq>
                  </Container:Directory>
                </rdf:Description>
              </rdf:RDF>
            </x:xmpmeta>
            """.formatted(timestamp, timestamp, videoByteLength);

        try (FileOutputStream fos = new FileOutputStream(taggedJpg)) {
            new JpegXmpRewriter().updateXmpXml(jpgFile, fos, xmpXml);
        }
    }

    public static void packMotionPhoto(File taggedJpg, File mp4Video, File finalMotionPhoto) throws Exception {
        byte[] imageBytes = Files.readAllBytes(taggedJpg.toPath());
        byte[] videoBytes = Files.readAllBytes(mp4Video.toPath());

        //Stream JPEG bytes first and then immediately stream MP4 bytes into the same
        try (FileOutputStream fos = new FileOutputStream(finalMotionPhoto)) {
            fos.write(imageBytes);
            fos.write(videoBytes);
        }
    }



}
