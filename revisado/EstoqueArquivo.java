import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;

public class EstoqueArquivo {
    private final Path estoque;
    private final Path movimentacoes;
    private String ultimaMovimentacao = "";

    public EstoqueArquivo() {
        this(Path.of("."));
    }

    public EstoqueArquivo(Path diretorio) {
        Path raiz = diretorio.toAbsolutePath().normalize();
        estoque = raiz.resolve("estoque.csv");
        movimentacoes = raiz.resolve("movimentacoes.txt");
    }

    /** Retorna zero para código ausente. Falhas de arquivo chegam ao chamador. */
    public synchronized int consultarQuantidade(String codigo) {
        validarCodigo(codigo);
        try {
            return lerSaldo().getOrDefault(codigo, 0);
        } catch (IOException erro) {
            throw new UncheckedIOException("Não foi possível consultar o estoque", erro);
        }
    }

    /** Registra uma saída positiva quando há saldo e atualiza o estado após a gravação. */
    public synchronized boolean registrarSaida(String codigo, int quantidade) {
        validarCodigo(codigo);
        if (quantidade <= 0) {
            throw new IllegalArgumentException("A quantidade deve ser positiva");
        }

        try {
            int disponivel = lerSaldo().getOrDefault(codigo, 0);
            if (quantidade > disponivel) {
                return false;
            }

            // A substituição atômica mantém o registro anterior se a escrita falhar.
            String historico = lerHistorico();
            if (!historico.isEmpty() && !historico.endsWith("\n")) {
                historico += "\n";
            }
            Path temporario = Files.createTempFile(movimentacoes.getParent(), "mov-", ".tmp");
            try {
                Files.writeString(temporario, historico + codigo + ";" + quantidade + "\n",
                        StandardCharsets.UTF_8);
                Files.move(temporario, movimentacoes, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException falha) {
                try {
                    Files.deleteIfExists(temporario);
                } catch (IOException limpeza) {
                    falha.addSuppressed(limpeza);
                }
                throw falha;
            }
            ultimaMovimentacao = codigo;
            return true;
        } catch (IOException erro) {
            throw new UncheckedIOException("Não foi possível registrar a saída", erro);
        }
    }

    public synchronized String getUltimaMovimentacao() {
        return ultimaMovimentacao;
    }

    private Map<String, Integer> lerSaldo() throws IOException {
        Map<String, Integer> saldos = new LinkedHashMap<>();
        try (BufferedReader leitor = Files.newBufferedReader(estoque, StandardCharsets.UTF_8)) {
            String linha;
            int numero = 0;
            while ((linha = leitor.readLine()) != null) {
                int quantidade = lerQuantidade(linha, "estoque.csv", ++numero);
                String codigo = linha.substring(0, linha.indexOf(';'));
                if (saldos.putIfAbsent(codigo, quantidade) != null) {
                    throw new IOException("Código duplicado em estoque.csv, linha " + numero);
                }
            }
        }

        int numero = 0;
        for (String linha : lerHistorico().lines().toList()) {
            int retirada = lerQuantidade(linha, "movimentacoes.txt", ++numero);
            String codigo = linha.substring(0, linha.indexOf(';'));
            int saldo = saldos.getOrDefault(codigo, -1);
            if (retirada == 0 || retirada > saldo) {
                throw new IOException("Movimentação incoerente na linha " + numero);
            }
            saldos.put(codigo, saldo - retirada);
        }
        return saldos;
    }

    private String lerHistorico() throws IOException {
        try {
            return Files.readString(movimentacoes, StandardCharsets.UTF_8);
        } catch (NoSuchFileException ausente) {
            // A ausência do histórico indica que nenhuma saída foi registrada.
            return "";
        }
    }

    private static int lerQuantidade(String linha, String arquivo, int numero) throws IOException {
        String[] colunas = linha.split(";", -1);
        try {
            if (colunas.length != 2) {
                throw new IllegalArgumentException("Esperadas duas colunas");
            }
            validarCodigo(colunas[0]);
            int quantidade = Integer.parseInt(colunas[1]);
            if (quantidade < 0) {
                throw new IllegalArgumentException("Saldo negativo");
            }
            return quantidade;
        } catch (IllegalArgumentException erro) {
            throw new IOException("Registro inválido em " + arquivo + ", linha " + numero, erro);
        }
    }

    private static void validarCodigo(String codigo) {
        if (codigo == null || codigo.isBlank() || codigo.indexOf(';') >= 0
                || codigo.indexOf('\r') >= 0 || codigo.indexOf('\n') >= 0) {
            throw new IllegalArgumentException("Código inválido");
        }
    }
}
