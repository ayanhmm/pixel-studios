package pixelstudios.web.builds;

import static testsupport.helpers.Check.check;
import java.util.Arrays;
import java.nio.file.Path;
import testsupport.helpers.Steps;
import testsupport.helpers.Proc;
import testsupport.helpers.J;
import testsupport.helpers.Ctx;
import testsupport.helpers.Api;

/** A phone video stored on its side is cropped as it is shown. Test group: rotated_video_crop. */
final class RotatedVideoTests {
    private RotatedVideoTests() {}

    /**
     * Code review 2026-12-08 #18: a phone video stored on its side with a rotation tag is cropped as it's shown (ffmpeg
     * turns its frames): here its right half (blue, as shown) is cut off, so only red is left.
     */
    static void rotatedVideoCrop(Ctx ctx) {
        if (!Api.addonThere("film-editor")) return;
        Steps.Made made = Steps.feReel(ctx, "rv18", 1);
        try {
            Path tmp = ctx.tmp();
            Path shown = tmp.resolve("rv18-shown.mp4");   // portrait as shown: left half red, right half blue
            Proc.must("ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=red:s=180x320:d=2", "-f", "lavfi", "-i", "color=c=blue:s=180x320:d=2",
                    "-filter_complex", "[0][1]hstack,crop=180:320:90:0[v]", "-map", "[v]", "-pix_fmt", "yuv420p", shown);
            Path side = tmp.resolve("rv18-side.mp4");   // stored on its side, with a tag that turns it back
            Proc.must("ffmpeg", "-y", "-v", "error", "-i", shown, "-vf", "transpose=1", "-pix_fmt", "yuv420p", tmp.resolve("rv18-t.mp4"));
            Proc.must("ffmpeg", "-y", "-v", "error", "-display_rotation", "90", "-i", tmp.resolve("rv18-t.mp4"), "-c", "copy", side);
            byte[] chk = Proc.run("ffmpeg", "-v", "error", "-i", side, "-frames:v", "1", "-f", "rawvideo", "-pix_fmt", "rgb24", "-").stdoutBytes();
            check(chk.length == 180 * 320 * 3 && (chk[0] & 255) > 180 && (chk[(160 * 180 + 170) * 3 + 2] & 255) > 180, "the test file isn't shown as expected");
            J m = Steps.upload("/api/film-editor/media?reel=" + made.r().str("id"), side, "rv18.mp4");
            Path out = Steps.place(ctx, made.r(), m.get("media"), J.obj("box", J.obj("x", 0.25, "y", 0.25, "w", 0.5, "h", 0.5), "crop", J.obj("l", 0, "t", 0, "r", 0.5, "b", 0), "fit", "fill"));
            for (double fx : new double[] {0.3, 0.5, 0.7}) {
                int[] px = Steps.pixel(out, 0.5, fx, 0.5);
                check(px[0] > 150 && px[2] < 100, fx, Arrays.toString(px));
            }
        } finally {
            Steps.drop(made.r(), made.p());
        }
    }
}
