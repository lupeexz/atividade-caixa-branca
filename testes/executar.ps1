param(
    [string]$JdkBin = '',
    [string[]]$Casos = @('C01','C02','C03','C04','C05','C06','C07','C08',
                        'S01','S02','S03','S04','S05','S06','S07','S08','S09')
)
$ErrorActionPreference = 'Stop'
$raiz = Split-Path $PSScriptRoot
$java = 'java'
$javac = 'javac'
if ($JdkBin) {
    $java = Join-Path $JdkBin 'java.exe'
    $javac = Join-Path $JdkBin 'javac.exe'
}
$null = Get-Command $java, $javac
$temporario = Join-Path ([IO.Path]::GetTempPath()) ('estoque-testes-' + [guid]::NewGuid())
$null = New-Item -ItemType Directory -Path $temporario
$falhas = 0
try {
    foreach ($versao in @('original','revisado')) {
        $classes = Join-Path $temporario $versao
        $null = New-Item -ItemType Directory -Path $classes
        & $javac -encoding UTF-8 -d $classes (Join-Path $raiz "$versao/EstoqueArquivo.java") (Join-Path $PSScriptRoot 'Casos.java')
        if ($LASTEXITCODE -ne 0) { throw "Falha ao compilar $versao" }
        foreach ($id in $Casos) {
            if ($id -notmatch '^[CS][0-9]{2}$') { throw "ID invalido: $id" }
            $ambiente = Join-Path $classes $id
            $null = New-Item -ItemType Directory -Path $ambiente
            Push-Location $ambiente
            try {
                & $java -cp $classes Casos $id $versao
                $codigo = $LASTEXITCODE
                if ($codigo -ne 0 -and $codigo -ne 2) { throw "Erro em $id ($versao)" }
                if ($versao -eq 'revisado' -and $codigo -eq 2) { $falhas++ }
            } finally {
                Pop-Location
            }
        }
    }
} finally {
    $alvo = (Resolve-Path -LiteralPath $temporario).Path
    $base = [IO.Path]::GetFullPath([IO.Path]::GetTempPath()).TrimEnd('\') + '\estoque-testes-'
    if ($alvo.StartsWith($base, [StringComparison]::OrdinalIgnoreCase)) {
        Remove-Item -LiteralPath $alvo -Recurse -Force
    }
}
if ($falhas -gt 0) { exit 1 }
