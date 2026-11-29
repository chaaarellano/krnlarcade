// krnl/arcade  CRT: lineas de barrido + mascara de apertura suave
#if defined(VERTEX)
#if __VERSION__ >= 130
#define COMPAT_VARYING out
#define COMPAT_ATTRIBUTE in
#else
#define COMPAT_VARYING varying
#define COMPAT_ATTRIBUTE attribute
#endif
#ifdef GL_ES
#define COMPAT_PRECISION mediump
#else
#define COMPAT_PRECISION
#endif
COMPAT_ATTRIBUTE vec4 VertexCoord;
COMPAT_ATTRIBUTE vec4 TexCoord;
COMPAT_VARYING vec4 TEX0;
uniform mat4 MVPMatrix;
void main() {
    gl_Position = MVPMatrix * VertexCoord;
    TEX0.xy = TexCoord.xy;
}
#elif defined(FRAGMENT)
#ifdef GL_ES
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
#endif
#if __VERSION__ >= 130
#define COMPAT_VARYING in
#define COMPAT_TEXTURE texture
out vec4 FragColor;
#else
#define COMPAT_VARYING varying
#define FragColor gl_FragColor
#define COMPAT_TEXTURE texture2D
#endif
uniform vec2 TextureSize;
uniform vec2 InputSize;
uniform vec2 OutputSize;
uniform sampler2D Texture;
COMPAT_VARYING vec4 TEX0;

// Sharp bilinear: escala entera nitida + un borde suave de 1 px para llenar la pantalla sin parpadeo.
vec3 sharp(vec2 uv) {
    vec2 texel = uv * TextureSize;
    vec2 scale = max(floor(OutputSize / InputSize), vec2(1.0));
    vec2 region = 0.5 - 0.5 / scale;
    vec2 d = fract(texel) - 0.5;
    vec2 f = (d - clamp(d, -region, region)) * scale + 0.5;
    return COMPAT_TEXTURE(Texture, (floor(texel) + f) / TextureSize).rgb;
}

void main() {
    vec3 c = sharp(TEX0.xy);
    // Linea de barrido: mas brillante al centro de cada linea original.
    float y = fract(TEX0.y * TextureSize.y);
    float scan = mix(0.55, 1.0, sin(y * 3.14159265));
    // Mascara RGB a nivel de pixel de pantalla.
    float m = mod(floor(gl_FragCoord.x), 3.0);
    vec3 mask = m < 1.0 ? vec3(1.0, 0.82, 0.82) : (m < 2.0 ? vec3(0.82, 1.0, 0.82) : vec3(0.82, 0.82, 1.0));
    // Compensa el brillo perdido.
    FragColor = vec4(clamp(c * scan * mask * 1.25, 0.0, 1.0), 1.0);
}
#endif
