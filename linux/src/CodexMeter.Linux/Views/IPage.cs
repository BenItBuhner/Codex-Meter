namespace CodexMeter.Linux.Views;

public interface IPage
{
    string Tag { get; }

    Adw.NavigationPage Page { get; }

    Gtk.ScrolledWindow Scroller { get; }

    void Detach();
}
