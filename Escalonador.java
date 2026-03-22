import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Escalonador Round Robin (quantum = numero de instrucoes)
 *
 * Estrutura esperada:
 * - Subdiretorio "programas" dentro do diretório de execução, contendo os arquivos de programa
 * (01.txt, 02.txt, ...) e o arquivo quantum.txt (com um inteiro).
 *
 * Gera um logfile "logXX.txt" onde XX é o quantum com 2 dígitos.
 */
public class Escalonador {

    private static final int MAX_COMANDOS = 21; // por enunciado

    private Deque<BCP> filaProntos = new ArrayDeque<>();
    private Deque<BCP> filaBloqueados = new ArrayDeque<>();
    private List<BCP> tabelaProcessos = new ArrayList<>();
    
    // Lista para guardar o histórico de todos os processos e calcular as estatísticas corretamente no final
    private List<BCP> historico = new ArrayList<>();

    private Log logger;
    private int quantum;

    public Escalonador(int quantum, Log logger) {
        this.quantum = quantum;
        this.logger = logger;
    }

    private static List<Path> listarArquivosProgramas(Path programasDir) throws IOException {
        if (!Files.exists(programasDir) || !Files.isDirectory(programasDir)) {
            throw new IOException("Diretório 'programas' não encontrado em: " + programasDir.toAbsolutePath());
        }
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(programasDir, "*.txt")) {
            List<Path> arquivos = new ArrayList<>();
            for (Path p : ds) {
                // Ignora quantum.txt se estiver dentro deste diretório
                if (p.getFileName().toString().equalsIgnoreCase("quantum.txt")) continue;
                arquivos.add(p);
            }
            Collections.sort(arquivos); // ordem alfabética pelo nome do arquivo
            return arquivos;
        }
    }

    private static String lerPrimeiraLinha(Path p) throws IOException {
        try (BufferedReader br = Files.newBufferedReader(p)) {
            return br.readLine();
        }
    }

    private static List<String> lerLinhas(Path p) throws IOException {
        try (BufferedReader br = Files.newBufferedReader(p)) {
            List<String> lines = new ArrayList<>();
            String l;
            boolean first = true;
            while ((l = br.readLine()) != null) {
                if (first) { first = false; continue; } // pula o nome (primeira linha)
                String t = l.trim();
                if (!t.isEmpty()) lines.add(t);
            }
            return lines;
        }
    }

    public void carregarProgramas(Path programasDir) throws IOException {
        List<Path> arquivos = listarArquivosProgramas(programasDir);
        for (Path arq : arquivos) {
            String nomePrograma = lerPrimeiraLinha(arq);
            if (nomePrograma == null) nomePrograma = arq.getFileName().toString();
            List<String> instrucoes = lerLinhas(arq);
            
            // limita e garante SAIDA no fim se já tiver
            List<String> limited = instrucoes.stream().limit(MAX_COMANDOS).collect(Collectors.toList());
            if (limited.isEmpty() || !limited.get(limited.size() - 1).equalsIgnoreCase("SAIDA")) {
                if (limited.size() < MAX_COMANDOS) {
                    limited.add("SAIDA");
                } else {
                    limited.set(limited.size() - 1, "SAIDA");
                }
            }
            
            String[] codigo = limited.toArray(new String[0]);
            BCP bcp = new BCP(nomePrograma.trim(), codigo);

            tabelaProcessos.add(bcp);
            historico.add(bcp); // Guarda no histórico para o cálculo final de médias
        }

        // inserir na fila de prontos na ordem em que tabelaProcessos está
        for (BCP p : tabelaProcessos) {
            p.estado = Estado.PRONTO;
            filaProntos.addLast(p);
            logger.info("Carregando " + p.nome);
        }
    }

    private void moverBloqueadosParaProntosSeZerou() {
        List<BCP> aMover = new ArrayList<>();
        for (BCP bcp : filaBloqueados) {
            if (bcp.tempoEspera <= 0) {
                aMover.add(bcp);
            }
        }
        for (BCP b : aMover) {
            filaBloqueados.remove(b);
            b.estado = Estado.PRONTO;
            filaProntos.addLast(b);
        }
    }

    private void decrementarTemposBloqueados() {
        for (BCP bcp : filaBloqueados) {
            bcp.tempoEspera--;
        }
    }

    public void executar() {
        // loop principal
        while (!filaProntos.isEmpty() || !filaBloqueados.isEmpty()) {
            
            // Ocioso: CPU não tem prontos, avança o tempo dos bloqueados
            if (filaProntos.isEmpty() && !filaBloqueados.isEmpty()) {
                decrementarTemposBloqueados();
                moverBloqueadosParaProntosSeZerou();
                continue;
            }

            BCP atual = filaProntos.pollFirst();
            if (atual == null) continue;
            
            atual.estado = Estado.EXECUTANDO;
            logger.info("Executando " + atual.nome);

            int instrExecutadasNesteSurto = 0;
            boolean saiuPorES = false;
            boolean terminou = false;

            for (int i = 0; i < quantum; i++) {
                String instr = atual.instrucaoAtual();
                if (instr == null) {
                    terminou = true;
                    break;
                }
                instr = instr.trim();

                if (instr.equalsIgnoreCase("COM")) {
                    instrExecutadasNesteSurto++;
                    atual.totalInstrExecutadas += 1;
                    atual.PC++;
                } else if (instr.equalsIgnoreCase("E/S") || instr.equalsIgnoreCase("ES")) {
                    instrExecutadasNesteSurto++;
                    atual.totalInstrExecutadas += 1;
                    atual.PC++;
                    
                    // CORREÇÃO: Prepara bloqueio, mas não adiciona à fila ainda
                    atual.tempoEspera = 2; 
                    atual.estado = Estado.BLOQUEADO;
                    atual.interruptsCount += 1; 
                    logger.info("E/S iniciada em " + atual.nome);
                    saiuPorES = true;
                    break; // Interrompe o quantum atual
                } else if (instr.equalsIgnoreCase("SAIDA")) {
                    instrExecutadasNesteSurto++;
                    atual.totalInstrExecutadas += 1;
                    atual.PC++;
                    atual.interruptsCount += 1; 
                    logger.info(String.format("%s terminado. X=%d. Y=%d", atual.nome, atual.X, atual.Y));
                    terminou = true;
                    break;
                } else {
                    // Atribuição
                    String[] parts = instr.split("=");
                    if (parts.length == 2) {
                        String reg = parts[0].trim();
                        int val = 0;
                        try {
                            val = Integer.parseInt(parts[1].trim());
                            if (reg.equalsIgnoreCase("X")) atual.X = val;
                            else if (reg.equalsIgnoreCase("Y")) atual.Y = val;
                        } catch (NumberFormatException ignored) {}
                    }
                    instrExecutadasNesteSurto++;
                    atual.totalInstrExecutadas += 1;
                    atual.PC++;
                }
            } // fim do for quantum

            // CORREÇÃO DE FLUXO E/S:
            // 1. Decrementa o tempo de quem *já estava* bloqueado antes deste surto de CPU
            decrementarTemposBloqueados();

            // 2. Mover bloqueados que zeraram o tempo de espera para Prontos
            moverBloqueadosParaProntosSeZerou();

            // 3. Só agora adicionamos o processo atual na fila de Bloqueados, se ele deu E/S
            if (saiuPorES) {
                filaBloqueados.addLast(atual);
                continue;
            }

            if (terminou) {
                tabelaProcessos.remove(atual);
                continue;
            }

            // Se terminou o quantum sem E/S e sem SAIDA
            if (!atual.terminou()) {
                atual.interruptsCount += 1;
                logger.info(String.format("Interrompendo %s após %d instruções", atual.nome, instrExecutadasNesteSurto));
                atual.estado = Estado.PRONTO;
                filaProntos.addLast(atual);
            } else {
                atual.interruptsCount += 1;
                logger.info(String.format("%s terminado. X=%d. Y=%d", atual.nome, atual.X, atual.Y));
                tabelaProcessos.remove(atual);
            }
        } // fim while

        gerarEstatisticasFinais();
    }

    private void gerarEstatisticasFinais() {
        if (historico.isEmpty()) {
            logger.info("MEDIA DE TROCAS: 0");
            logger.info("MEDIA DE INSTRUCOES: 0.0");
            logger.info("QUANTUM: " + quantum);
            return;
        }

        double totalInterrupcoesGeral = 0;
        double totalInstrucoesGeral = 0;

        for (BCP p : historico) {
            totalInterrupcoesGeral += p.interruptsCount;
            totalInstrucoesGeral += p.totalInstrExecutadas;
        }

        // CORREÇÃO DA MATEMÁTICA:
        double mediaTrocasPorProcesso = totalInterrupcoesGeral / historico.size();
        double mediaInstrPorQuantum = (totalInterrupcoesGeral == 0) ? 0 : (totalInstrucoesGeral / totalInterrupcoesGeral);

        logger.info(String.format(Locale.US, "MEDIA DE TROCAS: %.1f", mediaTrocasPorProcesso));
        logger.info(String.format(Locale.US, "MEDIA DE INSTRUCOES: %.2f", mediaInstrPorQuantum));
        logger.info(String.format("QUANTUM: %d", quantum));
    }

    public static void mainFlow(Path programasDir, int quantum, Path logPath) throws IOException {
        Log logger = new Log(logPath);
        Escalonador esc = new Escalonador(quantum, logger);
        esc.carregarProgramas(programasDir);
        esc.executar();
        logger.close();
    }

    public static void main(String[] args) {
        try {
            Path base = Paths.get(".").toAbsolutePath().normalize();
            Path programasDir = base.resolve("programas");
            Path quantumPath = programasDir.resolve("quantum.txt");
            
            if (!Files.exists(quantumPath)) {
                quantumPath = base.resolve("quantum.txt");
            }
            if (!Files.exists(quantumPath)) {
                System.err.println("Arquivo quantum.txt não encontrado em ./programas nem em ./");
                return;
            }
            
            int quantum = Integer.parseInt(Files.readAllLines(quantumPath).get(0).trim());
            String nomeLog = String.format("log%02d.txt", quantum);
            Path logPath = base.resolve(nomeLog);
            
            mainFlow(programasDir, quantum, logPath);
            System.out.println("Execução finalizada. Log gerado em: " + logPath.toAbsolutePath());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}