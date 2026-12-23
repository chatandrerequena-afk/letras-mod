package pe.letras;

/** Estilos de las letras 3D. */
public enum Style {
    CLASICO("Clásico", Motion.SUBIR, 1.0f, 0, false, 0xFFFFFF),
    NEON("Neón", Motion.POP, 1.1f, 0x7A0BC0, true, 0xFF8AF0),
    ARCOIRIS("Arcoíris", Motion.OLA, 1.1f, 0x202030, true, -1),
    FUEGO("Fuego", Motion.SUBIR, 1.2f, 0x5A0A00, true, 0xFFD23F, 0xFF7A18, 0xFF3B1F),
    HIELO("Hielo", Motion.FLOTAR, 1.0f, 0x0B3A5A, false, 0xE8FBFF, 0x9BE7FF, 0x5CC8FF),
    GALAXIA("Galaxia", Motion.ZOOM, 1.2f, 0x140A33, true, 0xC9A7FF, 0x7F8CFF, 0xFF9EDB),
    ORO("Oro", Motion.POP, 1.2f, 0x4A3200, true, 0xFFF3B0, 0xFFD24A, 0xE0A100),
    MATRIX("Matrix", Motion.MAQUINA, 1.0f, 0x002A08, false, 0x39FF6A),
    REBOTE("Rebote", Motion.REBOTE, 1.2f, 0, true, 0xFFE066),
    TEMBLOR("Temblor", Motion.TEMBLAR, 1.2f, 0x300000, true, 0xFF5D5D),
    GIRO("Giro", Motion.GIRAR, 1.1f, 0, true, 0x7CF5D0),
    LLUVIA("Lluvia", Motion.CAER, 1.0f, 0x0A1E4A, false, 0x8FC7FF),
    GIGANTE("Gigante", Motion.ZOOM, 2.0f, 0x000000, true, 0xFFFFFF),
    FANTASMA("Fantasma", Motion.FLOTAR, 1.1f, 0, false, 0xB9C4D6),
    ALGODON("Algodón", Motion.OLA, 1.1f, 0x5A1E46, true, 0xFFB3DA, 0xAEE2FF),
    MAQUINA("Máquina", Motion.MAQUINA, 1.0f, 0, false, 0xFFF1D6);

    public enum Motion { SUBIR, POP, OLA, FLOTAR, ZOOM, MAQUINA, REBOTE, TEMBLAR, GIRAR, CAER }

    public final String label;
    public final Motion motion;
    public final float scale;
    /** Color del borde (0 = sin borde). */
    public final int outline;
    public final boolean bold;
    /** -1 = arcoíris. */
    public final int[] colors;

    Style(String label, Motion motion, float scale, int outline, boolean bold, int... colors) {
        this.label = label;
        this.motion = motion;
        this.scale = scale;
        this.outline = outline;
        this.bold = bold;
        this.colors = colors;
    }
}
