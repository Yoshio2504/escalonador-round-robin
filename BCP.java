import java.util.Arrays;

public class BCP {
    public String nome;       // nome do programa
    public String[] codigo;   // segmento de texto (instrucoes), max 21
    public int PC;            // contador de programa (index em codigo)
    public int X, Y;          // registradores gerais
    public Estado estado;
    public int tempoEspera;   // usado quando bloqueado (n quanta)
    // estatísticas por processo:
    public int interruptsCount;        // número de vezes que foi interrompido (incluindo última)
    public int totalInstrExecutadas;   // soma das instruções executadas em todos os surtos

    public BCP(String nome, String[] codigo) {
        this.nome = nome;
        this.codigo = Arrays.copyOf(codigo, codigo.length);
        this.PC = 0;
        this.X = 0;
        this.Y = 0;
        this.estado = Estado.PRONTO;
        this.tempoEspera = 0;
        this.interruptsCount = 0;
        this.totalInstrExecutadas = 0;
    }

    public boolean terminou() {
        return PC >= codigo.length;
    }

    public String instrucaoAtual() {
        if (PC < 0 || PC >= codigo.length) return null;
        return codigo[PC].trim();
    }

    @Override
    public String toString() {
        return String.format("%s (PC=%d, X=%d, Y=%d, estado=%s)", nome, PC, X, Y, estado);
    }
}