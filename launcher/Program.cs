using System.Diagnostics;
using System.Net;
using System.Net.NetworkInformation;
using System.Net.Sockets;

var root = AppContext.BaseDirectory;
if (!File.Exists(Path.Combine(root, "app", "main.py")))
{
    root = Directory.GetCurrentDirectory();
}

Console.Title = "Sistema Conferencia Amazon";
Console.WriteLine("Sistema Conferencia Amazon");
Console.WriteLine($"Pasta: {root}");
Console.WriteLine();

Directory.CreateDirectory(Path.Combine(root, "data"));
Directory.CreateDirectory(Path.Combine(root, "uploads"));

var python = Path.Combine(root, ".venv", "Scripts", "python.exe");
if (!File.Exists(python))
{
    Console.WriteLine("Ambiente virtual nao encontrado. Criando .venv...");
    Run("python", "-m venv .venv", root);
}

if (!File.Exists(python))
{
    Console.WriteLine("Nao foi possivel encontrar .venv\\Scripts\\python.exe.");
    Console.WriteLine("Instale Python 3.11+ e tente novamente.");
    Console.ReadLine();
    return 1;
}

Console.WriteLine("Instalando/validando dependencias...");
Run(python, "-m pip install -r requirements.txt", root);

var localUrl = "http://127.0.0.1:8000";
var networkIp = GetNetworkIp();
var networkUrl = networkIp is null ? null : $"http://{networkIp}:8000";

Console.WriteLine();
Console.WriteLine("Iniciando servidor...");
Console.WriteLine($"Local: {localUrl}");
if (networkUrl is not null)
{
    Console.WriteLine($"Rede:  {networkUrl}");
}
Console.WriteLine();
Console.WriteLine("Para parar o sistema, feche esta janela ou pressione Ctrl+C.");
Console.WriteLine();

_ = Task.Run(async () =>
{
    await Task.Delay(2500);
    try
    {
        Process.Start(new ProcessStartInfo
        {
            FileName = localUrl,
            UseShellExecute = true,
        });
    }
    catch
    {
        // Abrir o navegador e apenas conveniencia; o servidor continua funcionando.
    }
});

return Run(
    python,
    "-m uvicorn app.main:app --host 0.0.0.0 --port 8000",
    root
);

static int Run(string fileName, string arguments, string workingDirectory)
{
    using var process = Process.Start(new ProcessStartInfo
    {
        FileName = fileName,
        Arguments = arguments,
        WorkingDirectory = workingDirectory,
        UseShellExecute = false,
    });

    if (process is null)
    {
        return 1;
    }

    process.WaitForExit();
    return process.ExitCode;
}

static string? GetNetworkIp()
{
    foreach (var network in NetworkInterface.GetAllNetworkInterfaces())
    {
        if (network.OperationalStatus != OperationalStatus.Up)
        {
            continue;
        }

        if (network.NetworkInterfaceType is NetworkInterfaceType.Loopback or NetworkInterfaceType.Tunnel)
        {
            continue;
        }

        var address = network.GetIPProperties()
            .UnicastAddresses
            .FirstOrDefault(item =>
                item.Address.AddressFamily == AddressFamily.InterNetwork
                && !IPAddress.IsLoopback(item.Address));

        if (address is not null)
        {
            return address.Address.ToString();
        }
    }

    return null;
}
