package io.iteralabs.ecocalendario;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import static io.iteralabs.ecocalendario.WasteHead.*;

/** Reproducible multinomial logistic regression on frozen MobileNet embeddings. */
public final class Train {
    private static final float[] center = new float[WIDTH];
    private static final float[][] weights = new float[LABELS.length][WIDTH];
    private static final float[] bias = new float[LABELS.length];

    record Example(int label, float[] vector) {}
    record Scores(int label, double[] probabilities) {}

    private static List<Scores> predict(List<Example> samples) {
        return samples.stream().map(e -> new Scores(e.label, probabilities(e.vector,weights,bias))).toList();
    }

    private static int evaluate(List<Scores> samples, float minimum, boolean print) {
        int accepted=0, correct=0, other=0, rejectedOther=0;
        int[][] confusion = new int[LABELS.length][LABELS.length];
        for (var e:samples) {
            int best = choose(e.probabilities,minimum);
            confusion[e.label][best]++;
            if (best != 0) {
                accepted++;
                if (best==e.label) correct++;
            }
            if (e.label==0) {
                other++;
                if (best==0) rejectedOther++;
            }
        }
        if (print) {
            System.out.printf("total=%d suggested=%d correct=%d rejectedUnknown=%d/%d threshold=%s%n",
                    samples.size(),accepted,correct,rejectedOther,other,minimum);
            for (int i=0;i<LABELS.length;i++) System.out.println(LABELS[i]+" "+Arrays.toString(confusion[i]));
        }
        return accepted>0 && correct*100>=85*accepted && rejectedOther*100>=90*other ? correct : -1;
    }

    public static void main(String[] args) throws IOException {
        var rows=Files.readAllLines(Path.of(args[0]));
        var seen=new HashSet<String>();
        var splits=Map.of("train",new ArrayList<Example>(),"validation",new ArrayList<Example>(),"test",new ArrayList<Example>());
        for(String row:rows.subList(1,rows.size())) {
            String[] fields=row.split(",");
            if (fields.length!=3 || !splits.containsKey(fields[2])) throw new IOException("Invalid split: "+row);
            int label=Arrays.asList(LABELS).indexOf(fields[1]);
            if (label<0 || !seen.add(fields[0])) throw new IOException("Invalid row: "+row);
            try (var stream=new DataInputStream(new BufferedInputStream(Files.newInputStream(Path.of(args[1],fields[0]+".features"))))) {
                float[] x=new float[WIDTH];
                for(int j=0;j<WIDTH;j++) x[j]=stream.readFloat();
                splits.get(fields[2]).add(new Example(label,x));
            }
        }
        var train=splits.get("train");
        for (var e:train) for(int j=0;j<WIDTH;j++) center[j]+=e.vector[j]/train.size();
        for (var split:splits.values()) split.replaceAll(e->new Example(e.label,normalized(e.vector,center)));
        System.out.println("train="+train.size());
        var random = new Random(2008);
        for (int epoch=0; epoch<90; epoch++) {
            Collections.shuffle(train,random);
            float step=0.25f/(1+epoch/30f);
            for(var e:train) {
                var scores=probabilities(e.vector,weights,bias);
                for(int i=0; i<LABELS.length; i++) {
                    float error=(float)(scores[i] - (i==e.label ? 1 : 0));
                    bias[i]-=step*error;
                    for (int j=0; j<WIDTH; j++)
                        weights[i][j]-=step*(error*e.vector[j]+0.00015f*weights[i][j]);
                }
            }
        }
        var validation=predict(splits.get("validation"));
        float minimum=1f;
        int best=-1;
        for(int p=55;p<=95;p++) {
            int result=evaluate(validation,p/100f,false);
            if(result>best) { best=result; minimum=p/100f; }
        }
        if (best<0) throw new IOException("No threshold met validation criteria");
        System.out.println("validation");
        evaluate(validation,minimum,true);
        try(var out=new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(Path.of(args[2]))))) {
            out.writeInt(MAGIC);
            out.writeFloat(minimum);
            for(float c:center) out.writeFloat(c);
            for(int i=0;i<LABELS.length;i++) {
                out.writeUTF(LABELS[i]);
                out.writeFloat(bias[i]);
                for(float value:weights[i]) out.writeFloat(value);
            }
        }
        System.out.println("test");
        evaluate(predict(splits.get("test")),minimum,true);
    }
}
