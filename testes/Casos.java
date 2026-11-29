import java.nio.file.*;
import java.util.Objects;

public class Casos {
    public static void main(String[] args) throws Exception {
        String id = args[0];
        Path csv = Path.of("estoque.csv");
        Path log = Path.of("movimentacoes.txt");
        EstoqueArquivo estoque = new EstoqueArquivo();
        String fixture = switch (id) {
            case "C01" -> "";
            case "C03" -> "B;5\nC;0\n";
            case "C04", "C05" -> null;
            case "C06" -> "A\n";
            case "C07" -> "A;abc\n";
            case "C08" -> "A;0\n";
            default -> "A;5\n";
        };
        if (fixture != null) Files.writeString(csv, fixture);
        if (id.equals("C05")) Files.createDirectory(csv);
        if (id.equals("S03")) Files.createDirectory(log);

        Object esperado = switch (id) {
            case "C01", "C03", "C08" -> 0;
            case "C02" -> 5;
            case "C04", "C05", "C06", "C07" -> "UncheckedIOException";
            case "S01", "S08" -> "false/false/";
            case "S02" -> "true/A;5/A/0";
            case "S03" -> "UncheckedIOException/";
            case "S04", "S05", "S06" -> "IllegalArgumentException/false/";
            case "S07" -> "true/false/1";
            case "S09" -> "true/true/A;2,A;1/2";
            default -> throw new IllegalArgumentException(id);
        };
        Object observado = switch (id) {
            case "S01" -> estado(saida(estoque, "A", 6), log, estoque);
            case "S02" -> {
                Object resultado = saida(estoque, "A", 5);
                String gravado = Files.exists(log) ? Files.readString(log).strip() : "(ausente)";
                yield resultado + "/" + gravado + "/" + estoque.getUltimaMovimentacao()
                        + "/" + consulta(estoque);
            }
            case "S03" -> saida(estoque, "A", 1) + "/" + estoque.getUltimaMovimentacao();
            case "S04" -> estado(saida(estoque, "A", 0), log, estoque);
            case "S05" -> estado(saida(estoque, "A", -1), log, estoque);
            case "S06" -> estado(saida(estoque, null, 0), log, estoque);
            case "S07" -> {
                Object primeira = saida(estoque, "A", 4);
                Object segunda = saida(estoque, "A", 4);
                yield primeira + "/" + segunda + "/" + consulta(estoque);
            }
            case "S08" -> estado(saida(estoque, "B", 1), log, estoque);
            case "S09" -> {
                Object primeira = saida(estoque, "A", 2);
                Object segunda = saida(estoque, "A", 1);
                String registros = Files.exists(log) ? String.join(",", Files.readAllLines(log)) : "(ausente)";
                yield primeira + "/" + segunda + "/" + registros + "/" + consulta(new EstoqueArquivo());
            }
            default -> consulta(estoque);
        };
        boolean passou = Objects.equals(esperado, observado);
        System.out.printf("%s | %s | esperado=[%s] | observado=[%s] | %s%n",
                args[1], id, esperado, observado, passou ? "PASSOU" : "FALHOU");
        if (!passou) System.exit(2);
    }

    private static String estado(Object resultado, Path log, EstoqueArquivo estoque) {
        return resultado + "/" + Files.exists(log) + "/" + estoque.getUltimaMovimentacao();
    }

    private static Object consulta(EstoqueArquivo estoque) {
        try {
            return estoque.consultarQuantidade("A");
        } catch (RuntimeException erro) {
            return erro.getClass().getSimpleName();
        }
    }

    private static Object saida(EstoqueArquivo estoque, String codigo, int quantidade) {
        try {
            return estoque.registrarSaida(codigo, quantidade);
        } catch (RuntimeException erro) {
            return erro.getClass().getSimpleName();
        }
    }
}
