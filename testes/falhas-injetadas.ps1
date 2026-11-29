param([string]$JdkBin = '')
$ErrorActionPreference = 'Stop'
$java = 'java'
$javac = 'javac'
if ($JdkBin) {
    $java = Join-Path $JdkBin 'java.exe'
    $javac = Join-Path $JdkBin 'javac.exe'
}
$null = Get-Command $java, $javac
$raiz = Split-Path $PSScriptRoot
$original = Get-Content -Raw -Encoding UTF8 (Join-Path $raiz 'original/EstoqueArquivo.java')
$leitor = 'new BufferedReader(new FileReader("estoque.csv"))'
$escritor = 'new FileWriter("movimentacoes.txt", true)'
if (!$original.Contains($leitor) -or !$original.Contains($escritor)) {
    throw 'Pontos de injeção ausentes no código original.'
}
$copia = $original.Replace($leitor, @'
new BufferedReader(new FileReader("estoque.csv")) {
    @Override public String readLine() throws IOException {
        if (Boolean.getBoolean("falha.leitura")) {
            System.out.println("Q5: abertura concluida; IOException injetada em readLine");
            throw new IOException("falha de leitura simulada");
        }
        return super.readLine();
    }
}
'@).Replace($escritor, @'
new FileWriter("movimentacoes.txt", true) {
    @Override public void write(String texto) throws IOException {
        System.out.println("S4: abertura concluida; IOException injetada em write");
        throw new IOException("falha de escrita simulada");
    }
}
'@)
$teste = @'
import java.nio.file.Files;
import java.nio.file.Path;

public class Falhas {
    public static void main(String[] args) throws Exception {
        Files.writeString(Path.of("estoque.csv"), "A;5\n");
        EstoqueArquivo estoque = new EstoqueArquivo();
        if (args[0].equals("Q5")) {
            int saldo = estoque.consultarQuantidade("A");
            if (saldo != 0) throw new AssertionError("Esperado saldo 0, obtido " + saldo);
            System.out.println("Q5 | esperado=0 | observado=" + saldo + " | PASSOU");
        } else {
            boolean saida = estoque.registrarSaida("A", 1);
            String ultima = estoque.getUltimaMovimentacao();
            if (saida || !ultima.isEmpty()) throw new AssertionError("Falha apos write");
            System.out.printf("S4 | esperado=false/[] | observado=%s/[%s] | PASSOU%n", saida, ultima);
        }
    }
}
'@
$base = [IO.Path]::GetFullPath([IO.Path]::GetTempPath())
$dir = Join-Path $base ('estoque-falhas-' + [guid]::NewGuid())
$null = New-Item -ItemType Directory -Path $dir
try {
    [IO.File]::WriteAllText((Join-Path $dir 'EstoqueArquivo.java'), $copia)
    [IO.File]::WriteAllText((Join-Path $dir 'Falhas.java'), $teste)
    Push-Location $dir
    try {
        & $javac -encoding UTF-8 EstoqueArquivo.java Falhas.java
        if ($LASTEXITCODE -ne 0) { throw 'Falha ao compilar a cópia instrumentada.' }
        foreach ($caso in 'Q5','S4') {
            $opcao = '-Dfalha.leitura=' + ($caso -eq 'Q5').ToString().ToLowerInvariant()
            $resultado = & $java $opcao -cp . Falhas $caso
            if ($LASTEXITCODE -ne 0 -or !($resultado -match "^$caso.*IOException injetada")) {
                throw "O ponto excepcional de $caso não foi confirmado."
            }
            $resultado
        }
    } finally {
        Pop-Location
    }
} finally {
    $alvo = (Resolve-Path -LiteralPath $dir).Path
    if ($alvo.StartsWith((Join-Path $base 'estoque-falhas-'), [StringComparison]::OrdinalIgnoreCase)) {
        Remove-Item -LiteralPath $alvo -Recurse -Force
    }
}
