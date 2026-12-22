package io.iteralabs.ecocalendario;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;

/** Learned object scores on the pooled MobileNet activations. No waste destinations here. */
final class WasteHead {
    static final int WIDTH = 512;
    static final int MAGIC = 0x45434f31;
    static final String[] LABELS = {"unknown", "bottle", "jar", "can", "cardboard", "paper", "tray"};
    private final float[] center = new float[WIDTH];
    private final float[][] coefficients = new float[LABELS.length][WIDTH];
    private final float[] intercept = new float[LABELS.length];
    private final float minimum;

    WasteHead(InputStream stream) throws IOException {
        var in = new DataInputStream(stream);
        if (in.readInt() != MAGIC) throw new IOException("Wrong model");
        minimum = in.readFloat();
        for (int j=0; j<WIDTH; j++) center[j]=in.readFloat();
        for (int i=0; i<LABELS.length; i++) {
            if (!LABELS[i].equals(in.readUTF())) throw new IOException("Wrong class order");
            intercept[i] = in.readFloat();
            for (int j=0; j<WIDTH; j++) coefficients[i][j] = in.readFloat();
        }
        if (in.read() != -1) throw new IOException("Trailing data");
    }

    static float[] normalized(float[] features, float[] center) {
        float[] vector = new float[WIDTH];
        double sum = 0;
        for (int j=0; j<WIDTH; j++) {
            vector[j] = features[j]-center[j];
            sum += vector[j]*vector[j];
        }
        float length = (float) Math.sqrt(sum);
        if (length>0) for (int j=0; j<WIDTH; j++) vector[j] /= length;
        return vector;
    }

    static double[] probabilities(float[] x, float[][] w, float[] bias) {
        double[] scores = new double[w.length];
        double maximum = Double.NEGATIVE_INFINITY;
        for (int i=0; i<w.length; i++) {
            double value = bias[i];
            for (int j=0; j<WIDTH; j++) value += w[i][j]*x[j];
            scores[i]=value;
            maximum = Math.max(maximum, value);
        }
        double sum = 0;
        for (int i=0; i<w.length; i++) sum += scores[i]=StrictMath.exp(scores[i]-maximum);
        for (int i=0; i<w.length; i++) scores[i]/=sum;
        return scores;
    }

    static int choose(double[] scores, float threshold) {
        int best = 0;
        for (int i=1; i<scores.length; i++) if (scores[i] > scores[best]) best = i;
        return scores[best] >= threshold ? best : 0;
    }

    String query(float[] features) {
        double[] scores = probabilities(normalized(features,center),coefficients,intercept);
        return switch (LABELS[choose(scores,minimum)]) {
            case "bottle" -> "bottiglia";
            case "jar" -> "barattolo";
            case "can" -> "lattina";
            case "cardboard" -> "cartone";
            case "paper" -> "carta";
            case "tray" -> "vaschetta";
            default -> null;
        };
    }
}
