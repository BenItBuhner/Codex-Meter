namespace CodexMeter.Core.Updates;

public enum UpdateStatus { Idle, Checking, UpToDate, Available, Downloading, Installing, Failed }

public enum InstallOutcome
{
    QuitToFinish,
    InstalledRestartLater,
    HandedOff,
}

public interface IUpdateInstaller
{
    UpdateTarget Target { get; }

    string? CannotInstallReason { get; }

    string DownloadDirectory { get; }

    Task<InstallOutcome> InstallAsync(DownloadedUpdate update, CancellationToken cancellationToken);
}

public sealed record UpdatePreferences
{
    public UpdateChannel? Channel { get; init; }
    public bool AutoCheck { get; init; } = true;
    public int CheckHours { get; init; } = 24;
    public bool Notify { get; init; } = true;
    public DateTimeOffset? LastCheck { get; init; }
    public string? LastNotified { get; init; }
}

public sealed class DesktopUpdater(UpdateClient client, IUpdateInstaller installer, string installedVersion,
    Func<UpdatePreferences> preferences, Action<Func<UpdatePreferences, UpdatePreferences>> savePreferences)
{
    private CancellationTokenSource? work;
    private DownloadedUpdate? downloaded;

    public ReleaseVersion? Installed { get; } = ReleaseVersion.Parse(installedVersion);
    public string InstalledText => Installed?.Normalized ?? installedVersion;
    public UpdateTarget Target => installer.Target;
    public string? CannotInstallReason => installer.CannotInstallReason;
    public bool IsTestFeed => client.IsTestFeed;

    public UpdateStatus Status { get; private set; } = UpdateStatus.Idle;
    public ReleaseInfo? Available { get; private set; }
    public ReleaseInfo? Latest { get; private set; }
    public double Progress { get; private set; }
    public string? Error { get; private set; }

    public bool Busy => Status is UpdateStatus.Checking or UpdateStatus.Downloading or UpdateStatus.Installing;

    public event Action? Changed;

    public event Action<ReleaseInfo>? UpdateFound;

    public Func<bool>? IsShowingUpdate { get; set; }

    public event Action? QuitRequested;

    public UpdateChannel Channel => UpdateChannels.Effective(preferences().Channel, Installed);

    public bool UserChoseChannel => preferences().Channel is not null;

    public bool IsReturnToStable => Available is { } release && UpdateChannels.IsReturnToStable(release, Installed);

    public void SetChannel(UpdateChannel channel)
    {
        savePreferences(p => p with { Channel = channel, LastNotified = null });
        Available = null;
        Latest = null;
        downloaded = null;
        Status = UpdateStatus.Idle;
        Changed?.Invoke();
    }

    public Task TickAsync(DateTimeOffset now)
    {
        var p = preferences();
        if (!p.AutoCheck || Busy || !UpdateCheckFrequency.IsDue(p.LastCheck, p.CheckHours, now)) return Task.CompletedTask;
        return CheckAsync(manual: false);
    }

    public async Task CheckAsync(bool manual = true)
    {
        if (Busy) return;
        Status = UpdateStatus.Checking;
        Error = null;
        Changed?.Invoke();
        work = new CancellationTokenSource();
        try
        {
            var releases = await client.CheckAsync(Channel, Target, work.Token);
            savePreferences(p => p with { LastCheck = DateTimeOffset.UtcNow });
            Latest = UpdateChannels.Tracked(releases, Channel);
            var update = UpdateChannels.SelectUpdate(releases, Installed, Channel, UserChoseChannel);
            if (update?.Version.Normalized != downloaded?.Release.Version.Normalized) downloaded = null;
            Available = update;
            Status = update is null ? UpdateStatus.UpToDate : UpdateStatus.Available;
            if (update is not null && preferences().Notify && preferences().LastNotified != update.Version.Normalized)
            {
                savePreferences(p => p with { LastNotified = update.Version.Normalized });
                if (!manual && !ShowingUpdate()) UpdateFound?.Invoke(update);
            }
        }
        catch (UpdateException error)
        {
            savePreferences(p => p with { LastCheck = DateTimeOffset.UtcNow });
            Fail(error.Message);
        }
        catch (OperationCanceledException)
        {
            Status = Available is null ? UpdateStatus.Idle : UpdateStatus.Available;
        }
        catch (Exception error)
        {
            Fail("Couldn't check for updates: " + error.Message);
        }
        finally
        {
            work = null;
            Changed?.Invoke();
        }
    }

    public async Task DownloadAndInstallAsync()
    {
        if (Busy || Available is not { } release) return;
        if (CannotInstallReason is not null) { Fail(CannotInstallReason); Changed?.Invoke(); return; }
        work = new CancellationTokenSource();
        try
        {
            if (downloaded is null || !File.Exists(downloaded.Path))
            {
                Status = UpdateStatus.Downloading;
                Progress = 0;
                Error = null;
                Changed?.Invoke();
                var progress = new Progress<double>(value =>
                {
                    Progress = value;
                    Changed?.Invoke();
                });
                downloaded = await client.DownloadAsync(release, Target, installer.DownloadDirectory, progress, work.Token);
            }
            Status = UpdateStatus.Installing;
            Changed?.Invoke();
            var outcome = await installer.InstallAsync(downloaded, work.Token);
            Status = outcome == InstallOutcome.QuitToFinish ? UpdateStatus.Installing : UpdateStatus.UpToDate;
            if (outcome != InstallOutcome.QuitToFinish) Available = null;
            Changed?.Invoke();
            if (outcome == InstallOutcome.QuitToFinish) QuitRequested?.Invoke();
        }
        catch (UpdateException error)
        {
            Fail(error.Message);
        }
        catch (OperationCanceledException)
        {
            Status = UpdateStatus.Available;
        }
        catch (Exception error)
        {
            Fail("Couldn't install the update: " + error.Message);
        }
        finally
        {
            work = null;
            Changed?.Invoke();
        }
    }

    public void Cancel() => work?.Cancel();

    private bool ShowingUpdate()
    {
        try { return IsShowingUpdate?.Invoke() ?? false; }
        catch (Exception) { return false; }
    }

    private void Fail(string message)
    {
        Error = message;
        Status = UpdateStatus.Failed;
    }

    public string? CardTitle => Available is not { } release ? null
        : IsReturnToStable ? $"Return to Codex Meter {release.Version.Normalized}"
        : $"Codex Meter {release.Version.Normalized} is ready";

    public string CardDetail => Status switch
    {
        UpdateStatus.Downloading => $"Downloading · {Progress:P0}",
        UpdateStatus.Installing => "Verified. Installing the update…",
        UpdateStatus.Failed => Error ?? "The update didn't finish.",
        _ when IsReturnToStable => "You're back on the stable channel. The stable release installs in place over this alpha build after checksum verification.",
        _ when Available?.Prerelease == true => "A signed alpha release is available. It's checked against the release's SHA-256 checksums before it installs.",
        _ => "A signed GitHub release is available. It's checked against the release's SHA-256 checksums before it installs.",
    };

    public string StatusText => Status switch
    {
        UpdateStatus.Checking => "Checking GitHub for updates…",
        UpdateStatus.Downloading => $"Downloading {Available?.Version.Normalized} · {Progress:P0}",
        UpdateStatus.Installing => "Verified. Installing the update…",
        UpdateStatus.Available when IsReturnToStable => $"Stable {Available!.Version.Normalized} is available. Installing it leaves the alpha channel.",
        UpdateStatus.Available => $"Codex Meter {Available!.Version.Normalized} is available.",
        UpdateStatus.UpToDate => Latest is null
            ? $"No {UpdateChannels.Label(Channel).ToLowerInvariant()} release for this computer yet. You're on {InstalledText}."
            : $"You're up to date ({InstalledText}).",
        UpdateStatus.Failed => Error ?? "The update check failed.",
        _ => LastCheckText,
    };

    public string LastCheckText => preferences().LastCheck is { } at
        ? $"Version {InstalledText}. Last checked {at.ToLocalTime():MMM d, h:mm tt}."
        : $"Version {InstalledText}.";
}
