package com.david.ex2lite;

import android.widget.SeekBar;

/** Escucha la barra de avance del reproductor (clase propia para no usar clases anónimas). */
final class VideoSeek implements SeekBar.OnSeekBarChangeListener {
    interface Host {
        void seekUser(int ms);
        void dragging(boolean on);
    }

    private final Host host;

    VideoSeek(Host host) { this.host = host; }

    @Override public void onProgressChanged(SeekBar s, int p, boolean user) { if (user) host.seekUser(p); }
    @Override public void onStartTrackingTouch(SeekBar s) { host.dragging(true); }
    @Override public void onStopTrackingTouch(SeekBar s) { host.dragging(false); }
}
