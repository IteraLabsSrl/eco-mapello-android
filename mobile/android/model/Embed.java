package io.iteralabs.ecocalendario;

import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.DataOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import javax.imageio.ImageIO;

/** Extract fixed 512-element pooled MobileNet embeddings with the same Java model as Android. */
public final class Embed {
    public static void main(String[] args) throws Exception {
        byte[] weights = Files.readAllBytes(Path.of(args[0]));
        Path images = Path.of(args[1]), output = Path.of(args[3]);
        List<Callable<Boolean>> tasks = new ArrayList<>();
        var rows = Files.readAllLines(Path.of(args[2]));
        for (String line : rows.subList(1,rows.size())) {
            String name = line.split(",")[0];
            if (!name.matches("(?:cardboard|plastic|metal|paper|glass|trash)/[a-z]+[0-9]+[.]jpg"))
                throw new IllegalArgumentException("Expected a TrashNet file: "+name);
            Path dest = output.resolve(name+".features");
            if (Files.isRegularFile(dest) && Files.size(dest) == 2048) continue;
            Files.createDirectories(dest.getParent());
            tasks.add(() -> {
                BufferedImage source = ImageIO.read(images.resolve(name).toFile());
                int side = Math.min(source.getWidth(),source.getHeight());
                int x = (source.getWidth()-side)/2, y = (source.getHeight()-side)/2;
                int size = MobileNet.SIZE;
                var area = new BufferedImage(size,size,BufferedImage.TYPE_INT_RGB);
                var g = area.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(source,0,0,size,size,x,y,x+side,y+side,null);
                g.dispose();
                var result = MobileNet.classify(new ByteArrayInputStream(weights),area.getRGB(0,0,size,size,null,0,size));
                try (var stream = new DataOutputStream(Files.newOutputStream(dest))) {
                    for (float value : result.features()) stream.writeFloat(value);
                }
                return true;
            });
        }
        var workers = Executors.newFixedThreadPool(4);
        try {
            for (var task: workers.invokeAll(tasks)) task.get();
        } finally { workers.shutdownNow(); }
        System.out.println("New embeddings: "+tasks.size());
    }
}
