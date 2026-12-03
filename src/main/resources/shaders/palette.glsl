// Общая функция палитр для всех шейдеров (подключается через #include).
// 0 — выключена, дальше по циклу F4.
vec3 applyPalette(vec3 c, int index) {
    if (index == 1) {                       // чёрно-белая
        float g = dot(c, vec3(0.299, 0.587, 0.114));
        return vec3(g);
    }
    if (index == 2) {                       // тёплая (сепия)
        return vec3(c.r, c.g * 0.62, c.b * 0.28);
    }
    if (index == 3) {                       // холодная (синяя)
        return vec3(c.r * 0.4, c.g * 0.75, c.b);
    }
    if (index == 4) {                       // зелёный люминофор (старый монитор)
        float g = dot(c, vec3(0.299, 0.587, 0.114));
        return vec3(g * 0.25, g, g * 0.25);
    }
    return c;
}
