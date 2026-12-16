using Avalonia;
using Avalonia.Controls;
using Avalonia.Controls.ApplicationLifetimes;
using Avalonia.Layout;
using Avalonia.Media;
using Avalonia.Platform.Storage;

namespace PipeDream.Ui;

/// <summary>
/// Android (single-view) adaptation, added for the Android port.
///
/// Avalonia on Android has no OS windows: Window.ShowDialog cannot work there.
/// On desktop this helper delegates to the real ShowDialog; on single-view it
/// hosts the dialog window's content as a modal overlay card in the main view
/// and completes when the dialog calls Close() (Closed fires for an unshown
/// window too). All upstream `Dialogs.ShowDialogAsync(dlg, this)` call sites route here.
///
/// Storage: Android's SAF picker returns content:// items with no local path,
/// while the editor is path-based. TryGetLocalPathOrCopy copies picked files
/// into the app's external files dir (visible in a file manager under
/// Android/data/de.frozican.pipedream/files) and returns that real path.
/// Folder picks resolve to a folder inside the same area, so projects live
/// there on Android. Save picks likewise land in that area.
/// </summary>
public static class Dialogs
{
    /// <summary>The overlay host panel in the single-view root (set by App).</summary>
    public static Panel? Host;

    /// <summary>The single-view top level, for storage/clipboard access.</summary>
    public static TopLevel? Root;

    public static bool IsSingleView =>
        Application.Current?.ApplicationLifetime is ISingleViewApplicationLifetime;

    public static IStorageProvider Storage(Control owner) =>
        TopLevel.GetTopLevel(owner)?.StorageProvider
        ?? Root?.StorageProvider
        ?? throw new InvalidOperationException("No storage provider available.");

    public static async Task ShowDialogAsync(Window dlg, Window owner)
    {
        if (!IsSingleView || Host is null)
        {
            await Dialogs.ShowDialogAsync(dlg, owner);
            return;
        }

        var content = dlg.Content as Control;
        dlg.Content = null;

        var title = new TextBlock
        {
            Text = string.IsNullOrWhiteSpace(dlg.Title) ? "Pipe Dream" : dlg.Title,
            FontWeight = FontWeight.Bold,
            VerticalAlignment = VerticalAlignment.Center,
            Margin = new Thickness(12, 8),
        };
        var closeBtn = new Button { Content = "✕", Margin = new Thickness(4) };
        closeBtn.Click += (_, _) => dlg.Close();
        var header = new DockPanel();
        DockPanel.SetDock(closeBtn, Dock.Right);
        header.Children.Add(closeBtn);
        header.Children.Add(title);

        var body = new DockPanel();
        DockPanel.SetDock(header, Dock.Top);
        body.Children.Add(header);
        if (content is not null)
            body.Children.Add(new ScrollViewer { Content = content });

        var card = new Border
        {
            Background = new SolidColorBrush(Color.Parse("#2B2B2B")),
            BorderBrush = new SolidColorBrush(Color.Parse("#555555")),
            BorderThickness = new Thickness(1),
            CornerRadius = new CornerRadius(8),
            Margin = new Thickness(12),
            HorizontalAlignment = HorizontalAlignment.Stretch,
            VerticalAlignment = VerticalAlignment.Stretch,
            Child = body,
        };
        foreach (var kv in dlg.Resources) card.Resources[kv.Key] = kv.Value;
        foreach (var style in dlg.Styles) card.Styles.Add(style);
        var dim = new Border
        {
            Background = new SolidColorBrush(Color.FromArgb(160, 0, 0, 0)),
            Child = card,
        };

        var done = new TaskCompletionSource();
        void OnClosed(object? s, EventArgs e) => done.TrySetResult();
        dlg.Closed += OnClosed;
        Host.Children.Add(dim);
        try { await done.Task; }
        finally
        {
            dlg.Closed -= OnClosed;
            Host.Children.Remove(dim);
        }
    }

    /// <summary>Where Android imports/exports/projects live (real filesystem).</summary>
    public static string AppFilesDir
    {
        get
        {
#if ANDROID
            var dir = global::Android.App.Application.Context.GetExternalFilesDir(null)?.AbsolutePath
                      ?? Environment.GetFolderPath(Environment.SpecialFolder.Personal);
#else
            var dir = Path.Combine(
                Environment.GetFolderPath(Environment.SpecialFolder.Personal), "PipeDream");
#endif
            Directory.CreateDirectory(dir);
            return dir;
        }
    }

    public static string? TryGetLocalPathOrCopy(this IStorageItem item)
    {
        if (item.TryGetLocalPathOrCopy() is { } local) return local;
        try
        {
            if (item is IStorageFile file)
            {
                var dest = Path.Combine(AppFilesDir, "imports", file.Name);
                Directory.CreateDirectory(Path.GetDirectoryName(dest)!);
                // Off the UI thread: SAF streams go through the content resolver.
                Task.Run(async () =>
                {
                    await using var src = await file.OpenReadAsync();
                    await using var dst = File.Create(dest);
                    await src.CopyToAsync(dst);
                }).GetAwaiter().GetResult();
                return dest;
            }
            // Folder pick (SAF tree): projects are created in app storage instead.
            var folder = Path.Combine(AppFilesDir, "projects", item.Name);
            Directory.CreateDirectory(folder);
            return folder;
        }
        catch
        {
            return null;
        }
    }
}
