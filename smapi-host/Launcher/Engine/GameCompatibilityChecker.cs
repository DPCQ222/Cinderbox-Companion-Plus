#nullable enable
using System;

namespace Launcher.Engine;

public enum CompatibilityCode
{
    Ok,
    GameNotInstalled,
    GameVersionUnparseable,
    GameVersionTooOld,
    SmapiNotInstalled,
    SmapiVersionUnparseable,
    SmapiVersionTooOld
}

public sealed record CompatibilityReport(
    CompatibilityCode Code,
    bool IsCompatible,
    string Message,
    string? DetectedGameVersion = null,
    string? DetectedSmapiVersion = null
);

/// <summary>
/// Pure .NET compatibility evaluator for Stardew Valley Android and embedded SMAPI core versions.
/// </summary>
public sealed class GameCompatibilityChecker
{
    public EngineVersion MinimumGameVersion { get; }
    public EngineVersion MinimumSmapiVersion { get; }

    public GameCompatibilityChecker(
        EngineVersion? minimumGameVersion = null,
        EngineVersion? minimumSmapiVersion = null)
    {
        MinimumGameVersion = minimumGameVersion ?? new EngineVersion(1, 6, 15, 2);
        MinimumSmapiVersion = minimumSmapiVersion ?? new EngineVersion(4, 1, 0);
    }

    public CompatibilityReport Evaluate(
        bool gameInstalled,
        string? gameVersionRaw,
        bool smapiInstalled,
        string? smapiVersionRaw)
    {
        if (!gameInstalled)
        {
            return new CompatibilityReport(
                CompatibilityCode.GameNotInstalled,
                false,
                "未检测到正版《星露谷物语》Android 安装包，请先安装游戏本体。"
            );
        }

        if (!EngineVersion.TryParse(gameVersionRaw, out var gameVer))
        {
            return new CompatibilityReport(
                CompatibilityCode.GameVersionUnparseable,
                false,
                $"无法识别已安装的游戏版本号：{gameVersionRaw ?? "(空)"}",
                DetectedGameVersion: gameVersionRaw
            );
        }

        if (gameVer < MinimumGameVersion)
        {
            return new CompatibilityReport(
                CompatibilityCode.GameVersionTooOld,
                false,
                $"当前游戏版本 {gameVer} 过低，需要 {MinimumGameVersion} 或更高版本。",
                DetectedGameVersion: gameVer.ToString()
            );
        }

        if (!smapiInstalled)
        {
            return new CompatibilityReport(
                CompatibilityCode.SmapiNotInstalled,
                false,
                "尚未安装 SMAPI 核心，请先在「SMAPI 引擎中心」安装。",
                DetectedGameVersion: gameVer.ToString()
            );
        }

        if (!EngineVersion.TryParse(smapiVersionRaw, out var smapiVer))
        {
            return new CompatibilityReport(
                CompatibilityCode.SmapiVersionUnparseable,
                false,
                $"无法识别 SMAPI 版本号：{smapiVersionRaw ?? "(空)"}",
                DetectedGameVersion: gameVer.ToString(),
                DetectedSmapiVersion: smapiVersionRaw
            );
        }

        if (smapiVer < MinimumSmapiVersion)
        {
            return new CompatibilityReport(
                CompatibilityCode.SmapiVersionTooOld,
                false,
                $"SMAPI 版本 {smapiVer} 过低，需要 {MinimumSmapiVersion} 或更高版本。",
                DetectedGameVersion: gameVer.ToString(),
                DetectedSmapiVersion: smapiVer.ToString()
            );
        }

        return new CompatibilityReport(
            CompatibilityCode.Ok,
            true,
            $"环境兼容：游戏 {gameVer} + SMAPI {smapiVer}",
            DetectedGameVersion: gameVer.ToString(),
            DetectedSmapiVersion: smapiVer.ToString()
        );
    }
}
