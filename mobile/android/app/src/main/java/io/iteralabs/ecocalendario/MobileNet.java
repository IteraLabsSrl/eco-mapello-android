package io.iteralabs.ecocalendario;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Fixed MobileNet V1 0.5/160 graph. Local inference on a single RGB crop, without native code. */
final class MobileNet {
    static final int SIZE = 160;
    private static final int[] CHANNELS = {32,64,64,128,128,256,256,256,256,256,256,512,512};
    record Prediction(int index, double probability, float[] features) {
        Prediction(int index, double probability) { this(index,probability,null); }
    }

    private MobileNet() {}

    static Prediction classify(InputStream weights, int[] pixels) throws IOException {
        if (pixels.length != SIZE * SIZE) throw new IllegalArgumentException("Invalid crop size");
        DataInputStream input = new DataInputStream(weights);
        float[] rgb = new float[pixels.length * 3];
        int offset = 0;
        for (int pixel : pixels) {
            for (int shift = 16; shift >= 0; shift -= 8) {
                rgb[offset++] = ((pixel >>> shift) & 255) / 127.5f - 1f;
            }
        }
        int side = SIZE / 2, channels = 16;
        float[] features = spatial(input, rgb, SIZE, 3, 2, true);
        for (int next : CHANNELS) {
            if (Thread.currentThread().isInterrupted()) throw new IOException("Cancelled");
            int stride = channels != 16 && channels != next ? 2 : 1;
            features = spatial(input, features, side, channels, stride, false);
            side /= stride;
            features = project(input, features, channels, next, true);
            channels = next;
        }
        float[] mean = new float[channels];
        for (int i=0; i<features.length; i++) mean[i % channels] += features[i] / (side * side);
        float[] logits = project(input, mean, channels, 1001, false);
        if (input.read() != -1) throw new IOException("Unexpected model data");
        int best = 0;
        for (int i=1; i<logits.length; i++) if (logits[i] > logits[best]) best = i;
        double denominator = 0;
        for (float value : logits) denominator += Math.exp(value - logits[best]);
        return new Prediction(best, 1 / denominator, mean);
    }

    private static float[] read(DataInputStream input, int count) throws IOException {
        byte[] raw = new byte[count * 4];
        input.readFully(raw);
        float[] result = new float[count];
        ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(result);
        return result;
    }

    private static float relu(float x) { return Math.min(6f, Math.max(0f, x)); }

    // 3x3 with TensorFlow SAME padding. The first layer mixes RGB, later ones are depthwise.
    private static float[] spatial(DataInputStream input, float[] pixels, int side, int channels,
                                   int stride, boolean first) throws IOException {
        int out = first ? 16 : channels;
        int width = side / stride;
        int pad = stride == 1 ? 1 : 0;
        float[] weights = read(input, (first ? out : 1) * 9 * channels);
        float[] bias = read(input, out);
        float[] result = new float[width * width * out];
        int pos = 0;
        for (int y=0; y<width; y++) {
            for (int x=0; x<width; x++) {
                System.arraycopy(bias, 0, result, pos, out);
                for (int k=0; k<9; k++) {
                    int iy = y * stride + k / 3 - pad, ix = x * stride + k % 3 - pad;
                    if (iy < 0 || ix < 0 || iy >= side || ix >= side) continue;
                    int p = (iy * side + ix) * channels;
                    if (first) {
                        for (int c=0; c<out; c++) {
                            int w = (c * 9 + k) * channels;
                            result[pos+c] += pixels[p]*weights[w] + pixels[p+1]*weights[w+1] + pixels[p+2]*weights[w+2];
                        }
                    } else {
                        int w = k * channels;
                        for (int c=0; c<out; c++) result[pos+c] += pixels[p+c] * weights[w+c];
                    }
                }
                for (int c=0; c<out; c++) result[pos+c] = relu(result[pos+c]);
                pos += out;
            }
        }
        return result;
    }

    // Pointwise convolutions and the final classification layer use output-major weights.
    private static float[] project(DataInputStream input, float[] values, int in, int out, boolean clamp)
            throws IOException {
        float[] weights = read(input, in * out);
        float[] bias = read(input, out);
        float[] result = new float[values.length / in * out];
        int pos = 0;
        for (int p=0; p<values.length; p+=in) {
            int w = 0;
            for (int j=0; j<out; j++) {
                float sum = bias[j];
                for (int i=0; i<in; i++) sum += values[p+i] * weights[w++];
                result[pos++] = clamp ? relu(sum) : sum;
            }
        }
        return result;
    }
}
