#nullable enable
using System;
using System.IO;
using System.Reflection;
using Launcher.Engine;

namespace Launcher.Tests;

[AttributeUsage(AttributeTargets.Method)]
internal sealed class TestCaseAttribute : Attribute { }

internal static class Assert
{
    public static void True(bool condition, string message = "Expected true")
    {
        if (!condition) throw new Exception(message);
    }

    public static void False(bool condition, string message = "Expected false")
    {
        if (condition) throw new Exception(message);
    }

    public static void Equal<T>(T expected, T actual, string? message = null)
    {
        if (!Equals(expected, actual))
            throw new Exception(message ?? $"Expected '{expected}', got '{actual}'");
    }
}

internal static class EngineTests
{
    [TestCase]
    public static void EngineVersion_ParsesAndComparesSemVerAndFourPartVersions()
    {
        Assert.True(EngineVersion.TryParse("1.6.15.2", out var v16152));
        Assert.True(EngineVersion.TryParse("v1.6.15.3", out var v16153));
        Assert.True(EngineVersion.TryParse("4.1.10-beta.1", out var vBeta));
        Assert.True(EngineVersion.TryParse("4.1.10", out var vRel));

        Assert.True(v16152 < v16153, "1.6.15.2 should be < 1.6.15.3");
        Assert.True(vBeta < vRel, "Prerelease should sort before release");
        Assert.False(EngineVersion.TryParse("not-a-version", out _));
        Assert.Equal("1.6.15.2", v16152.ToString());
        Assert.Equal("4.1.10-beta.1", vBeta.ToString());
    }

    [TestCase]
    public static void CompatibilityChecker_ReportsSpecificFailureReasons()
    {
        var checker = new GameCompatibilityChecker();

        var missingGame = checker.Evaluate(false, null, true, "4.1.10");
        Assert.False(missingGame.IsCompatible);
        Assert.Equal(CompatibilityCode.GameNotInstalled, missingGame.Code);

        var oldGame = checker.Evaluate(true, "1.5.6.39", true, "4.1.10");
        Assert.False(oldGame.IsCompatible);
        Assert.Equal(CompatibilityCode.GameVersionTooOld, oldGame.Code);

        var missingSmapi = checker.Evaluate(true, "1.6.15.3", false, null);
        Assert.False(missingSmapi.IsCompatible);
        Assert.Equal(CompatibilityCode.SmapiNotInstalled, missingSmapi.Code);

        var oldSmapi = checker.Evaluate(true, "1.6.15.3", true, "3.18.6");
        Assert.False(oldSmapi.IsCompatible);
        Assert.Equal(CompatibilityCode.SmapiVersionTooOld, oldSmapi.Code);

        var ok = checker.Evaluate(true, "1.6.15.3", true, "4.1.10");
        Assert.True(ok.IsCompatible);
        Assert.Equal(CompatibilityCode.Ok, ok.Code);
    }

    [TestCase]
    public static void RuntimeValidator_DetectsMissingAndCorruptedCoreFiles()
    {
        var validator = new RuntimeValidator();
        string tempDir = Path.Combine(Path.GetTempPath(), "junimo-rt-test-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(tempDir);
        try
        {
            var missingRes = validator.ValidateSmapiDirectory(tempDir);
            Assert.False(missingRes.IsValid);
            Assert.Equal(3, missingRes.MissingFiles.Count);

            // Write 2 valid files and 1 truncated file
            File.WriteAllBytes(Path.Combine(tempDir, "StardewModdingAPI.dll"), new byte[4096]);
            File.WriteAllBytes(Path.Combine(tempDir, "StardewModdingAPI.Toolkit.dll"), new byte[4096]);
            File.WriteAllBytes(Path.Combine(tempDir, "StardewModdingAPI.Toolkit.CoreInterfaces.dll"), new byte[64]);

            var corruptRes = validator.ValidateSmapiDirectory(tempDir);
            Assert.False(corruptRes.IsValid);
            Assert.Equal(0, corruptRes.MissingFiles.Count);
            Assert.Equal(1, corruptRes.CorruptedFiles.Count);

            File.WriteAllBytes(Path.Combine(tempDir, "StardewModdingAPI.Toolkit.CoreInterfaces.dll"), new byte[2048]);
            var okRes = validator.ValidateSmapiDirectory(tempDir);
            Assert.True(okRes.IsValid);

            // Native lib validation
            var missingNative = validator.ValidateNativeLibrary(tempDir);
            Assert.False(missingNative.IsValid);
            File.WriteAllBytes(Path.Combine(tempDir, "libmonosgen-2.0.so"), new byte[200_000]);
            var okNative = validator.ValidateNativeLibrary(tempDir);
            Assert.True(okNative.IsValid);
        }
        finally
        {
            Directory.Delete(tempDir, recursive: true);
        }
    }

    [TestCase]
    public static void LifecycleStateMachine_BlocksDuplicateLaunchesAndDetectsTimeout()
    {
        long fakeNow = 1_000L;
        var fsm = new GameLifecycleStateMachine(clockMs: () => fakeNow, startupTimeoutMs: 10_000L);

        Assert.Equal(GameProcessState.Stopped, fsm.Snapshot.State);
        Assert.True(fsm.TryBeginLaunch(out _));
        Assert.Equal(GameProcessState.Preparing, fsm.Snapshot.State);

        // Duplicate launch while preparing must be rejected
        Assert.False(fsm.TryBeginLaunch(out var reason));
        Assert.True(!string.IsNullOrEmpty(reason));

        // Transition to Starting, then simulate timeout
        fsm.MarkStarting(pid: 4242);
        fakeNow += 11_000L;
        Assert.True(fsm.EvaluateTimeout());
        Assert.Equal(GameProcessState.Crashed, fsm.Snapshot.State);

        // After Crashed, user can cleanly launch again
        Assert.True(fsm.TryBeginLaunch(out _));
        fsm.MarkRunning(pid: 5151);
        Assert.Equal(GameProcessState.Running, fsm.Snapshot.State);
        Assert.Equal(5151, fsm.Snapshot.GamePid);

        // Stopping blocks launch until Stopped
        fsm.MarkStopping();
        Assert.False(fsm.TryBeginLaunch(out _));
        fsm.MarkStopped();
        Assert.True(fsm.TryBeginLaunch(out _));
    }
}

internal static class Program
{
    public static int Main()
    {
        int passed = 0;
        int failed = 0;

        foreach (var method in typeof(EngineTests).GetMethods(BindingFlags.Public | BindingFlags.Static))
        {
            if (method.GetCustomAttribute<TestCaseAttribute>() is null) continue;
            try
            {
                method.Invoke(null, null);
                Console.WriteLine($"[PASS] {method.Name}");
                passed++;
            }
            catch (TargetInvocationException ex)
            {
                Console.Error.WriteLine($"[FAIL] {method.Name}: {ex.InnerException?.Message ?? ex.Message}");
                failed++;
            }
            catch (Exception ex)
            {
                Console.Error.WriteLine($"[FAIL] {method.Name}: {ex.Message}");
                failed++;
            }
        }

        Console.WriteLine($"C# Engine Tests: {passed} passed, {failed} failed.");
        return failed == 0 ? 0 : 1;
    }
}
