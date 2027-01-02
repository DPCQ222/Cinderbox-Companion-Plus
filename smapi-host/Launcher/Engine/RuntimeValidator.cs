#nullable enable
using System;
using System.Collections.Generic;
using System.IO;

namespace Launcher.Engine;

public sealed record RuntimeValidationResult(
    bool IsValid,
    IReadOnlyList<string> MissingFiles,
    IReadOnlyList<string> CorruptedFiles,
    string Summary
);

/// <summary>
/// Validates critical SMAPI / game runtime directories and core files before launch.
/// Pure .NET filesystem validation so it is fully unit-testable.
/// </summary>
public sealed class RuntimeValidator
{
    private static readonly string[] RequiredSmapiFiles =
    {
        "StardewModdingAPI.dll",
        "StardewModdingAPI.Toolkit.dll",
        "StardewModdingAPI.Toolkit.CoreInterfaces.dll"
    };

    public RuntimeValidationResult ValidateSmapiDirectory(string? smapiDirPath)
    {
        if (string.IsNullOrWhiteSpace(smapiDirPath) || !Directory.Exists(smapiDirPath))
        {
            return new RuntimeValidationResult(
                false,
                RequiredSmapiFiles,
                Array.Empty<string>(),
                "SMAPI 核心目录不存在，需要重新安装 SMAPI。"
            );
        }

        var missing = new List<string>();
        var corrupted = new List<string>();

        foreach (string relName in RequiredSmapiFiles)
        {
            string fullPath = Path.Combine(smapiDirPath, relName);
            if (!File.Exists(fullPath))
            {
                missing.Add(relName);
                continue;
            }

            var info = new FileInfo(fullPath);
            if (info.Length < 1024)
            {
                corrupted.Add($"{relName} (size={info.Length}B)");
            }
        }

        bool valid = missing.Count == 0 && corrupted.Count == 0;
        string summary = valid
            ? "SMAPI 核心文件完整"
            : $"SMAPI 核心校验失败：缺失 {missing.Count} 项，异常 {corrupted.Count} 项";

        return new RuntimeValidationResult(valid, missing, corrupted, summary);
    }

    public RuntimeValidationResult ValidateNativeLibrary(string? nativeLibDir, string libName = "libmonosgen-2.0.so")
    {
        if (string.IsNullOrWhiteSpace(nativeLibDir) || !Directory.Exists(nativeLibDir))
        {
            return new RuntimeValidationResult(
                false,
                new[] { libName },
                Array.Empty<string>(),
                $"原生库目录不存在：{nativeLibDir ?? "(空)"}"
            );
        }

        string path = Path.Combine(nativeLibDir, libName);
        if (!File.Exists(path))
        {
            return new RuntimeValidationResult(
                false,
                new[] { libName },
                Array.Empty<string>(),
                $"缺少关键运行库 {libName}"
            );
        }

        var info = new FileInfo(path);
        if (info.Length < 100_000)
        {
            return new RuntimeValidationResult(
                false,
                Array.Empty<string>(),
                new[] { $"{libName} (size={info.Length}B)" },
                $"运行库 {libName} 体积异常，可能已损坏"
            );
        }

        return new RuntimeValidationResult(true, Array.Empty<string>(), Array.Empty<string>(), $"运行库 {libName} 正常");
    }
}
