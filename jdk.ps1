# Shared JDK lookup for the Windows build and local tests.
function Get-JdkBin {
    if ($env:JAVA_HOME) {
        $bin = Join-Path $env:JAVA_HOME 'bin'
        if (Test-Path -LiteralPath "$bin\javac.exe") { return $bin }
        throw 'JAVA_HOME must point to a JDK, not its bin directory.'
    }
    $compiler = Get-Command javac.exe -ErrorAction SilentlyContinue
    if ($compiler) { return (Split-Path $compiler.Source -Parent) }
    $localJdk = Join-Path $env:LOCALAPPDATA 'Programs\MicrosoftJDK17'
    if (Test-Path -LiteralPath $localJdk) {
        $compiler = Get-ChildItem $localJdk -Filter javac.exe -Recurse | Select-Object -First 1
        if ($compiler) { return $compiler.DirectoryName }
    }
    throw 'Install JDK 17 and set JAVA_HOME.'
}
