import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Path;

public class Log {
    private BufferedWriter writer;

    public Log(Path path) throws IOException {
        writer = new BufferedWriter(new FileWriter(path.toFile()));
    }

    public void info(String linha) {
        System.out.println(linha); // opcional: printa no console também
        try {
            writer.write(linha);
            writer.newLine();
            writer.flush();
        } catch (IOException e) {
            System.err.println("Falha escrevendo log: " + e.getMessage());
        }
    }

    public void close() {
        try {
            writer.close();
        } catch (IOException e) {
            // ignore
        }
    }
}