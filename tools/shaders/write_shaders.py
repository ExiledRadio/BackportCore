#!/usr/bin/env python3
"""Writes Core's own shader files for resource packs made for Minecraft 1.17 to 26.4.

A pack usually replaces half of a shader and leans on the game's other half: its includes, the vertex shader next to its
fragment shader, the file that pairs them. Core brings files with the same names, inputs, outputs and settings, so the
pack's half finds what it expects. The code in them is Core's own, written here. The shortest ones only hand their inputs on:
the names say all there is to say, so those read much like the game's.
One description per shader serves every version, and this script writes out each version's text.

    python tools/shaders/write_shaders.py     rewrites src/main/resources/assets/backportcore/shader_files

tools/shaders/ShaderCompare.java draws each file beside the game's own and compares the pictures.
"""
import json
import os
import shutil

VERSIONS = ['1.17', '1.20.1', '1.21.1', '1.21.4', '1.21.5', '1.21.8', '1.21.10', '1.21.11', '26.1', '26.2', '26.3', '26.4']
V117, V1201, V1211, V1214, V1215, V1218, V12110, V12111, V261, V262, V263, V264 = range(12)
OUT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src', 'main', 'resources', 'assets', 'backportcore',
                                    'shader_files'))

FILES = {}  # path -> [function(version) -> text or None]


def put(path, write):
    FILES.setdefault(path, []).append(write)


class Shader:
    """One stage of one version's shader: collects declarations, then the lines of main()."""

    def __init__(self, v, vertex):
        self.v, self.vertex = v, vertex
        self.new = v >= V1218       # settings in blocks, two fog distances
        self.located = v >= V263    # every input and output has a number
        self.index = 'gl_VertexIndex' if self.located else 'gl_VertexID'
        self.head, self.decl, self.body, self.funcs = [], [], [], []
        self.n = {'in': 0, 'out': 0}

    def use(self, *names):
        for n in names:
            line = '#include <minecraft:%s.glsl>' % n if self.located else '#moj_import <%s%s.glsl>' % ('minecraft:' if self.v >= V1214 else '', n)
            if line not in self.head:
                self.head.append(line)

    def io(self, way, type, name, at=None, flat=False):
        n = self.n[way] if at is None else at
        self.n[way] = n + 1
        self.decl.append('%s%s%s %s %s;' % ('layout(location = %d) ' % n if self.located else '', 'flat ' if flat else '', way, type, name))

    def into(self, *pairs):
        for p in pairs:
            self.io('in', *p.split())

    def out(self, *pairs):
        for p in pairs:
            self.io('out', *p.split())

    def uni(self, *pairs):
        self.decl += ['uniform %s;' % p for p in pairs]

    def block(self, name, *members):
        self.decl.append(block(name, *members).rstrip('\n'))

    def add(self, *lines):
        self.body += lines

    def func(self, text):
        self.funcs.append(text.strip('\n'))

    # ---- what most shaders share

    def camera(self):
        """The matrices, for a vertex shader."""
        if self.new:
            self.use('dynamictransforms', 'projection')
        else:
            self.uni('mat4 ModelViewMat', 'mat4 ProjMat')

    def tint(self):
        if self.new:
            self.use('dynamictransforms')
        else:
            self.uni('vec4 ColorModulator')

    def fog_out(self):
        if self.v >= V1201:
            self.use('fog')
            if not self.new:
                self.uni('int FogShape')
        self.out(*(['float sphericalVertexDistance', 'float cylindricalVertexDistance'] if self.new else ['float vertexDistance']))

    def fog_distance(self, pos='Position'):
        if self.new:
            self.add('sphericalVertexDistance = fog_spherical_distance(%s);' % pos, 'cylindricalVertexDistance = fog_cylindrical_distance(%s);' % pos)
        elif self.v >= V1211:
            self.add('vertexDistance = fog_distance(%s, FogShape);' % pos)
        elif self.v == V1201:
            self.add('vertexDistance = fog_distance(ModelViewMat, %s, FogShape);' % pos)
        else:
            self.add('vertexDistance = length((ModelViewMat * vec4(%s, 1.0)).xyz);' % pos)

    def fog_in(self, color=True):
        self.use('fog')
        if self.new:
            self.into('float sphericalVertexDistance', 'float cylindricalVertexDistance')
        else:
            self.uni('float FogStart', 'float FogEnd', *(['vec4 FogColor'] if color else []))
            self.into('float vertexDistance')

    def fogged(self, color='color'):
        if self.new:
            return ('apply_fog(%s, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, '
                    'FogRenderDistanceStart, FogRenderDistanceEnd, FogColor)' % color)
        return 'linear_fog(%s, vertexDistance, FogStart, FogEnd, FogColor)' % color

    def unfogged(self):
        """1 where there is no fog, 0 where nothing is seen through it."""
        if self.new:
            return ('1.0 - total_fog_value(sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, '
                    'FogRenderDistanceStart, FogRenderDistanceEnd)')
        return 'linear_fog_fade(vertexDistance, FogStart, FogEnd)'

    def place(self, pos='Position'):
        self.add('gl_Position = ProjMat * ModelViewMat * vec4(%s, 1.0);' % pos)

    def normal_out(self):
        if self.v <= V1201:
            self.out('vec4 normal')
            self.add('normal = ProjMat * ModelViewMat * vec4(Normal, 0.0);')

    def text(self):
        t = ['#version %d' % (150 if self.v < V12110 else 330)]
        if self.located:
            t.append('#extension GL_ARB_separate_shader_objects : require')
        t += [''] + self.head + ([''] if self.head else []) + self.decl
        for f in self.funcs:
            t += ['', f]
        t += ['', 'void main() {'] + [l if l.startswith('#') else '    ' + l for l in self.body] + ['}', '']
        return '\n'.join(t)


def stage(path, make, since, until):
    def write(v):
        if not since <= v <= until:
            return None
        s = Shader(v, path.endswith('.vsh'))
        make(s)
        return s.text()
    put(path, write)


def core(name, since=V117, until=V264, vertex=None, fragment=None):
    """A pair under shaders/core, in the versions that have it."""
    if vertex:
        stage('shaders/core/%s.vsh' % name, vertex, since, until)
    if fragment:
        stage('shaders/core/%s.fsh' % name, fragment, since, until)


# ---- includes

def include(name, since, body):
    def write(v):
        if v < since:
            return None
        t = body(v).strip('\n') + '\n'
        if v >= V263:
            guard = 'BACKPORTCORE_%s_GLSL' % name.upper()
            return '#ifndef %s\n#define %s\n\n%s\n#endif\n' % (guard, guard, t)
        return '#version %d\n\n%s' % (150 if v < V12110 else 330, t)
    put('shaders/include/%s.glsl' % name, write)


def block(name, *members):
    return 'layout(std140) uniform %s {\n%s\n};\n' % (name, '\n'.join('    %s;' % m for m in members))


OLD_FOG = '''
// How much of the fog's color covers something this far away: none before the start, all of it from the end on.
vec4 linear_fog(vec4 inColor, float vertexDistance, float fogStart, float fogEnd, vec4 fogColor) {
    float cover = vertexDistance >= fogEnd ? 1.0 : smoothstep(fogStart, fogEnd, vertexDistance);
    return vertexDistance <= fogStart ? inColor : vec4(mix(inColor.rgb, fogColor.rgb, cover * fogColor.a), inColor.a);
}

// What is left of something that fades out in fog.
float linear_fog_fade(float vertexDistance, float fogStart, float fogEnd) {
    return vertexDistance <= fogStart ? 1.0 : vertexDistance >= fogEnd ? 0.0 : 1.0 - smoothstep(fogStart, fogEnd, vertexDistance);
}
'''

NEW_FOG = '''
// 0 up to the start, 1 from the end on, a straight line between.
float linear_fog_value(float vertexDistance, float fogStart, float fogEnd) {
    if (vertexDistance <= fogStart) {
        return 0.0;
    }
    return vertexDistance >= fogEnd ? 1.0 : (vertexDistance - fogStart) / (fogEnd - fogStart);
}

// The thicker of the air's own fog (a ball) and the one that hides the edge of the world (a cylinder).
float total_fog_value(float sphericalVertexDistance, float cylindricalVertexDistance, float airStart, float airEnd, float edgeStart, float edgeEnd) {
    return max(linear_fog_value(sphericalVertexDistance, airStart, airEnd), linear_fog_value(cylindricalVertexDistance, edgeStart, edgeEnd));
}

vec4 apply_fog(vec4 inColor, float sphericalVertexDistance, float cylindricalVertexDistance, float airStart, float airEnd, float edgeStart,
        float edgeEnd, vec4 fogColor) {
    float cover = total_fog_value(sphericalVertexDistance, cylindricalVertexDistance, airStart, airEnd, edgeStart, edgeEnd);
    return vec4(mix(inColor.rgb, fogColor.rgb, cover * fogColor.a), inColor.a);
}

float fog_spherical_distance(vec3 pos) {
    return length(pos);
}

float fog_cylindrical_distance(vec3 pos) {
    return max(length(pos.xz), abs(pos.y));
}
'''


def fog(v):
    if v >= V1218:
        return block('Fog', 'vec4 FogColor', 'float FogEnvironmentalStart', 'float FogEnvironmentalEnd', 'float FogRenderDistanceStart',
                     'float FogRenderDistanceEnd', 'float FogSkyEnd', 'float FogCloudsEnd') + NEW_FOG
    if v == V1201:
        return OLD_FOG + '''
// Shape 0 is a ball around the camera, any other an upright cylinder.
float fog_distance(mat4 modelViewMat, vec3 pos, int shape) {
    float around = length((modelViewMat * vec4(pos.x, 0.0, pos.z, 1.0)).xyz);
    float above = length((modelViewMat * vec4(0.0, pos.y, 0.0, 1.0)).xyz);
    return shape == 0 ? length((modelViewMat * vec4(pos, 1.0)).xyz) : max(around, above);
}
'''
    if v >= V1211:
        return OLD_FOG + '''
// Shape 0 is a ball around the camera, any other an upright cylinder.
float fog_distance(vec3 pos, int shape) {
    return shape == 0 ? length(pos) : max(length(pos.xz), abs(pos.y));
}
'''
    return OLD_FOG


include('fog', V117, fog)

OLD_LIGHTMAP = '''
// Block and sky light, 0 to 240 each, as a place in the 16 by 16 lightmap.
vec4 minecraft_sample_lightmap(sampler2D lightMap, ivec2 uv) {
    return texture(lightMap, clamp(vec2(uv) / 256.0, 0.5 / 16.0, 15.5 / 16.0));
}
'''


def light(v):
    t = '#define MINECRAFT_LIGHT_POWER   (0.6)\n#define MINECRAFT_AMBIENT_LIGHT (0.4)\n'
    if v >= V1218:
        t += '\n' + block('Lighting', 'vec3 Light0_Direction', 'vec3 Light1_Direction')
    if v < V12110:
        t += '''
// Light from two sides on top of what is always there.
vec4 minecraft_mix_light(vec3 lightDir0, vec3 lightDir1, vec3 normal, vec4 color) {
    vec2 lit = max(vec2(dot(normal, lightDir0), dot(normal, lightDir1)), vec2(0.0));
    return vec4(color.rgb * min(MINECRAFT_AMBIENT_LIGHT + MINECRAFT_LIGHT_POWER * (lit.x + lit.y), 1.0), color.a);
}
'''
    else:
        t += '''
// How squarely a face looks at each of the two lights; below 0 it looks away.
vec2 minecraft_compute_light(vec3 lightDir0, vec3 lightDir1, vec3 normal) {
    return vec2(dot(normal, lightDir0), dot(normal, lightDir1));
}

vec4 minecraft_mix_light_separate(vec2 light, vec4 color) {
    vec2 lit = max(light, vec2(0.0));
    return vec4(color.rgb * min(MINECRAFT_AMBIENT_LIGHT + MINECRAFT_LIGHT_POWER * (lit.x + lit.y), 1.0), color.a);
}

vec4 minecraft_mix_light(vec3 lightDir0, vec3 lightDir1, vec3 normal, vec4 color) {
    return minecraft_mix_light_separate(minecraft_compute_light(lightDir0, lightDir1, normal), color);
}
'''
    return t + (OLD_LIGHTMAP if v <= V1215 else '')


include('light', V117, light)


def sample_lightmap(v):
    t = '''
// Block and sky light, 0 to 240 each, as a place in the 16 by 16 lightmap: the middle of a cell for a whole level.
vec4 sample_lightmap(sampler2D lightMap, ivec2 uv) {
    return texture(lightMap, clamp(vec2(uv) / 256.0 + 0.5 / 16.0, 0.5 / 16.0, 15.5 / 16.0));
}
'''
    return t if v < V264 else '''
// Block and sky light, 0 to 1 each, as a place in the 16 by 16 lightmap.
vec4 sample_lightmap(sampler2D lightMap, vec2 uv) {
    return texture(lightMap, clamp(uv + 0.5 / 16.0, 0.5 / 16.0, 15.5 / 16.0));
}

// The same light as whole numbers to 255.
vec4 sample_lightmap(sampler2D lightMap, ivec2 uv) {
    return sample_lightmap(lightMap, vec2(uv) / 255.0);
}
'''


include('sample_lightmap', V261, sample_lightmap)
include('matrix', V117, lambda v: '''
mat2 mat2_rotate_z(float radians) {
    float c = cos(radians);
    float s = sin(radians);
    return mat2(c, -s, s, c);
}
''')
include('projection', V117, lambda v: (block('Projection', 'mat4 ProjMat') if v >= V1218 else '') + '''
// A place on the screen from a projected one: x and y from 0 to w instead of -w to w.
vec4 projection_from_position(vec4 position) {
    return vec4((position.xy + position.w) * 0.5, position.zw);
}
''')
include('dynamictransforms', V1218, lambda v: block('DynamicTransforms', *(
    ['mat4 ModelViewMat', 'mat4 TextureMat', 'vec4 ColorModulator', 'vec3 ModelOffset'] if v >= V263
    else ['mat4 ModelViewMat', 'vec4 ColorModulator', 'vec3 ModelOffset', 'mat4 TextureMat'] + (['float LineWidth'] if v < V12111 else []))))
include('globals', V1218, lambda v: block('Globals', *(
    ['ivec3 CameraBlockPos', 'float GlintAlpha', 'vec3 CameraOffset', 'float GameTime', 'vec2 ScreenSize', 'int MenuBlurRadius', 'int UseRgss'] if v >= V263
    else (['ivec3 CameraBlockPos', 'vec3 CameraOffset'] if v >= V12111 else [])
    + ['vec2 ScreenSize', 'float GlintAlpha', 'float GameTime', 'int MenuBlurRadius'] + (['int UseRgss'] if v >= V12111 else []))))
include('chunksection', V12111, lambda v: block('ChunkSection', *(
    ['ivec3 ChunkPosition', 'float ChunkVisibility'] + (['ivec2 BufferStartOffsets'] if v == V264 else []) if v >= V263
    else ['mat4 ModelViewMat', 'float ChunkVisibility', 'ivec2 TextureSize', 'ivec3 ChunkPosition'])))
include('terrainglobals', V263, lambda v: block('TerrainUniform', 'mat4 ModelViewMat', 'ivec2 TextureSize'))
include('fullscreen_triangle', V264, lambda v: '''
// A triangle that covers the screen, which goes from -1 to 1: its corners are (-1, -1), (3, -1) and (-1, 3).
vec2 fullscreen_triangle_position() {
    return vec2(gl_VertexIndex == 1 ? 3.0 : -1.0, gl_VertexIndex == 2 ? 3.0 : -1.0);
}
''')

SAMPLING = '''
// Pixel art that stays sharp up close and smooth at an angle: the edge between two texels is blended over one pixel of the screen.
vec4 sampleNearest(sampler2D source, vec2 uv, vec2 pixelSize, vec2 du, vec2 dv, vec2 texelScreenSize) {
    vec2 texel = uv / pixelSize;
    vec2 edge = round(texel);
    vec2 past = clamp((texel - edge) * pixelSize / texelScreenSize, -0.5, 0.5);
    return textureGrad(source, (edge + past) * pixelSize, du, dv);
}

vec4 sampleNearest(sampler2D source, vec2 uv, vec2 pixelSize) {
    vec2 du = dFdx(uv);
    vec2 dv = dFdy(uv);
    return sampleNearest(source, uv, pixelSize, du, dv, sqrt(du * du + dv * dv));
}

// Four samples on a turned grid within the pixel. 1.12.2 has no such setting, so Core never asks for it.
vec4 sampleRGSS(sampler2D source, vec2 uv, vec2 pixelSize) {
    vec2 du = dFdx(uv);
    vec2 dv = dFdy(uv);
    vec2 size = sqrt(du * du + dv * dv);
    return 0.25 * (sampleNearest(source, uv + du * 0.125 + dv * 0.375, pixelSize, du, dv, size)
            + sampleNearest(source, uv - du * 0.375 + dv * 0.125, pixelSize, du, dv, size)
            + sampleNearest(source, uv - du * 0.125 - dv * 0.375, pixelSize, du, dv, size)
            + sampleNearest(source, uv + du * 0.375 - dv * 0.125, pixelSize, du, dv, size));
}
'''
include('texture_sampling', V263, lambda v: SAMPLING)

# Order-independent transparency is a way of drawing 1.12.2 does not have: Core never defines OIT. A pack's shader that
# imports these files finds them, and their parts for it stay out, as with that setting off.
include('oit', V263, lambda v: '''
#ifdef OIT
void executeAlphaOnlyPhase(float deviceDepth, float alpha) {
}
#endif
''')
include('oit_common', V263, lambda v: '''
#include <minecraft:projection.glsl>

const float OIT_FULLY_OPAQUE_ALPHA = 0.99;
const float OIT_FULLY_OPAQUE_TOTAL_TRANSMITTANCE = 0.02;
''')
for part in ('oit_add_transmittance', 'oit_depth_bounds', 'oit_depth_sample', 'oit_sample'):
    include(part, V263, lambda v: '// Only for order-independent transparency, which Core never turns on.')


# ---- the GUI, the sky

def flat_vertex(textured=False, colored=False, color_first=False):
    """A corner with a picture's place and a color."""
    def make(s):
        s.camera()
        order = [x for x, on in (('uv', textured), ('color', colored)) if on]
        order = order[::-1] if color_first else order
        s.into('vec3 Position', *('vec2 UV0' if x == 'uv' else 'vec4 Color' for x in order))
        s.out(*('vec2 texCoord0' if x == 'uv' else 'vec4 vertexColor' for x in order))
        s.place()
        s.add(*('texCoord0 = UV0;' if x == 'uv' else 'vertexColor = Color;' for x in order))
    return make


def flat_fragment(textured=False, colored=False):
    """The picture times the color; what is fully clear is not drawn, so it hides nothing. To 1.21.1 nearly clear is enough for a tinted picture."""
    def make(s):
        s.tint()
        if textured:
            s.uni('sampler2D Sampler0')
            s.into('vec2 texCoord0')
        if colored:
            s.into('vec4 vertexColor')
        s.out('vec4 fragColor')
        s.add('vec4 color = %s;' % ' * '.join((['texture(Sampler0, texCoord0)'] if textured else []) + (['vertexColor'] if colored else [])),
              *(cutoff('0.1') if textured and colored and s.v <= V1211 else ['if (color.a == 0.0) {', '    discard;', '}']), 'fragColor = color * ColorModulator;')
    return make


core('position_color', vertex=flat_vertex(colored=True), fragment=flat_fragment(colored=True))
core('position_tex', vertex=flat_vertex(textured=True), fragment=flat_fragment(textured=True))
core('position_tex_color', vertex=flat_vertex(True, True), fragment=flat_fragment(True, True))
core('rendertype_gui', V1201, V1211, flat_vertex(colored=True), flat_fragment(colored=True))
core('gui', V1214, V264, flat_vertex(colored=True), flat_fragment(colored=True))


def world_border_v(s):
    s.camera()
    if not s.new:
        s.uni('mat4 TextureMat', 'vec3 ModelOffset')
    s.into('vec3 Position', 'vec2 UV0')
    s.out('vec2 texCoord0')
    s.place('Position + ModelOffset')
    s.add('texCoord0 = (TextureMat * vec4(UV0, 0.0, 1.0)).xy;')


core('rendertype_world_border', V1215, V262, world_border_v, flat_fragment(textured=True))
core('world_border', V263, V264, world_border_v, flat_fragment(textured=True))


def position_v(s):
    s.camera()
    s.into('vec3 Position')
    s.fog_out()
    s.place()
    s.fog_distance()


def position_f(s):
    s.fog_in()
    s.tint()
    s.out('vec4 fragColor')
    s.add('fragColor = %s;' % s.fogged('ColorModulator'))


def sky_f(s):
    s.fog_in()
    s.tint()
    s.out('vec4 fragColor')
    s.add('fragColor = apply_fog(ColorModulator, sphericalVertexDistance, cylindricalVertexDistance, 0.0, FogSkyEnd, FogSkyEnd, FogSkyEnd, FogColor);')


def stars_f(s):
    s.tint()
    s.out('vec4 fragColor')
    s.add('fragColor = ColorModulator;')


core('position', vertex=position_v, fragment=position_f)
core('sky', V1218, V264, position_v, sky_f)
core('stars', V1218, V264, flat_vertex(), stars_f)


# ---- things in the world

def lit(s):
    """The lightmap's color for this corner."""
    if s.v >= V261:
        s.use('sample_lightmap')
        return 'sample_lightmap(Sampler2, UV2)'
    return 'texelFetch(Sampler2, UV2 / 16, 0)'


def cutoff(limit):
    return ['if (color.a < %s) {' % limit, '    discard;', '}']


def rotated(s):
    """1.18.2 to 1.20.4 measure a mob's fog without the view's turn."""
    if s.v == V1201:
        s.uni('mat3 IViewRotMat')
        return 'IViewRotMat * Position'
    return 'Position'


def particle_v(s):
    s.camera()
    s.into('vec3 Position', 'vec2 UV0', 'vec4 Color', 'ivec2 UV2')
    s.uni('sampler2D Sampler2')
    s.fog_out()
    s.out('vec2 texCoord0', 'vec4 vertexColor')
    s.place()
    s.fog_distance()
    s.add('texCoord0 = UV0;', 'vertexColor = Color * %s;' % lit(s))


COLOR_FIRST = ('vec4 vertexColor', 'vec2 texCoord0')


def picture_f(order=COLOR_FIRST, limit='0.1', extra=()):
    """The picture times the color, in fog; what is nearly clear is not drawn."""
    def make(s):
        s.uni('sampler2D Sampler0')
        s.fog_in()
        s.tint()
        s.into(*order, *(x for x in extra if x != 'vec4 normal' or s.v <= V1201))
        s.out('vec4 fragColor')
        s.add('vec4 color = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;')
        if limit:
            s.add(*cutoff(limit))
        s.add('fragColor = %s;' % s.fogged())
    return make


core('particle', vertex=particle_v, fragment=picture_f(('vec2 texCoord0', 'vec4 vertexColor')))


def old_clouds_v(s):
    s.camera()
    textured = s.v == V1211
    s.into('vec3 Position', *(['vec2 UV0'] if textured else []), 'vec4 Color')
    if textured:
        s.out('vec2 texCoord0')
        s.add('vec3 pos = Position;', 'texCoord0 = UV0;')
    else:
        s.uni('vec3 ModelOffset', 'vec4 ColorModulator')
        s.add('vec3 pos = Position + ModelOffset;')
    s.fog_out()
    s.out('vec4 vertexColor')
    s.place('pos')
    s.fog_distance('(ModelViewMat * vec4(pos, 1.0)).xyz' if textured else 'pos')
    s.add('vertexColor = Color;' if textured else 'vertexColor = Color * ColorModulator;')


def old_clouds_f(s):
    if s.v == V1211:
        return picture_f(('vec2 texCoord0', 'vec4 vertexColor'))(s)
    s.fog_in()
    s.into('vec4 vertexColor')
    s.out('vec4 fragColor')
    s.add('fragColor = %s;' % s.fogged('vertexColor'))


core('rendertype_clouds', V1211, V1215, old_clouds_v, old_clouds_f)

CORNER = '''
// One of the four corners of a cell's face, each of x, y and z either 0 or 1.
// Faces: 0 down, 1 up, 2 north, 3 south, 4 west, 5 east.
vec3 corner(int face, int number) {
    float a = number == 1 || number == 2 ? 1.0 : 0.0;   // the corners go around the face
    float b = number >= 2 ? 1.0 : 0.0;
    if (face == 0) {
        return vec3(1.0 - b, 0.0, a);
    }
    if (face == 1) {
        return vec3(b, 1.0, a);
    }
    if (face == 2) {
        return vec3(b, a, 0.0);
    }
    if (face == 3) {
        return vec3(1.0 - b, a, 1.0);
    }
    return face == 4 ? vec3(0.0, a, 1.0 - b) : vec3(1.0, a, b);
}

// The top is brightest, then east and west, north and south, and the bottom.
float shade(int face) {
    return face == 1 ? 1.0 : face >= 4 ? 0.9 : face >= 2 ? 0.8 : 0.7;
}
'''


def faces_v(s):
    s.use('fog')
    s.camera()
    s.block('CloudInfo', 'vec4 CloudColor', 'vec3 CloudOffset', 'vec3 CellSize')
    s.uni('isamplerBuffer CloudFaces')
    s.out('float vertexDistance', 'vec4 vertexColor')
    s.func(CORNER)
    s.add('// Three numbers a face: half the cell\'s x and z, then the side (bits 0 to 2) and what else there is to know.',
          'int at = %s / 4 * 3;' % s.index,
          'int info = texelFetch(CloudFaces, at + 2).r;',
          'int face = info & 7;',
          'bool inside = (info & 16) != 0;',
          'bool asTop = (info & 32) != 0;',
          'ivec2 cell = ivec2(texelFetch(CloudFaces, at).r, texelFetch(CloudFaces, at + 1).r) * 2 + ivec2((info >> 7) & 1, (info >> 6) & 1);',
          'int number = %s %% 4;' % s.index,
          'vec3 pos = (corner(face, inside ? 3 - number : number) + vec3(cell.x, 0.0, cell.y)) * CellSize + CloudOffset;')
    s.place('pos')
    s.add('vertexDistance = fog_spherical_distance(pos);',
          'vertexColor = vec4(vec3(shade(asTop ? 1 : face)), %s) * CloudColor;' % ('0.8' if s.v < V12111 else '1.0'))


def faces_f(s):
    s.use('fog')
    s.into('float vertexDistance', 'vec4 vertexColor')
    s.out('vec4 fragColor')
    s.add('fragColor = vec4(vertexColor.rgb, vertexColor.a * (1.0 - linear_fog_value(vertexDistance, 0.0, FogCloudsEnd)));')


core('rendertype_clouds', V1218, V262, faces_v, faces_f)
core('clouds', V263, V264, faces_v, faces_f)


# ---- blocks

def old_block_v(s):
    s.use('light')
    s.camera()
    s.uni('vec3 ChunkOffset', 'sampler2D Sampler2')
    s.into('vec3 Position', 'vec4 Color', 'vec2 UV0', 'ivec2 UV2', 'vec3 Normal')
    s.fog_out()
    s.out('vec4 vertexColor', 'vec2 texCoord0')
    s.add('vec3 pos = Position + ChunkOffset;')
    s.place('pos')
    s.fog_distance('pos')
    s.add('vertexColor = Color * minecraft_sample_lightmap(Sampler2, UV2);', 'texCoord0 = UV0;')
    s.normal_out()


for layer, clear in (('solid', None), ('cutout', '0.1'), ('cutout_mipped', '0.5'), ('translucent', None), ('tripwire', '0.1')):
    core('rendertype_' + layer, V117, V1211, old_block_v, picture_f(COLOR_FIRST, clear, ('vec4 normal',)))


def terrain_v(s):
    if s.v < V12111:
        s.camera()
        if not s.new:
            s.use('light')
            s.uni('vec3 ModelOffset')
    else:
        s.use('globals', 'projection', 'chunksection', *(['terrainglobals'] if s.located else []))
    s.into('vec3 Position', 'vec4 Color', 'vec2 UV0', 'ivec2 UV2')
    s.uni('sampler2D Sampler2')
    s.fog_out()
    s.out('vec4 vertexColor', 'vec2 texCoord0', *(['float chunkVisibility'] if s.located else []))
    if V1218 <= s.v < V261:
        s.func(OLD_LIGHTMAP if s.v < V12110 else OLD_LIGHTMAP.replace('vec2(uv) / 256.0', 'vec2(uv) / 256.0 + 0.5 / 16.0'))
    s.add('vec3 pos = Position + %s;' % ('ModelOffset' if s.v < V12111 else 'vec3(ChunkPosition - CameraBlockPos) + CameraOffset'))
    s.place('pos')
    s.fog_distance('pos')
    s.add('vertexColor = Color * %s;' % (lit(s) if s.v >= V261 else 'minecraft_sample_lightmap(Sampler2, UV2)'), 'texCoord0 = UV0;')
    if s.located:
        s.add('// Within a chunk of the camera all is there at once; the fading in begins further out.',
              'chunkVisibility = mix(1.0, ChunkVisibility, clamp(length(pos) / 16.0 - 1.0, 0.0, 1.0));')


def terrain_f(s):
    s.uni('sampler2D Sampler0')
    s.fog_in()
    if s.v < V12111:
        s.tint()
    else:
        s.use('globals', 'chunksection', *(['texture_sampling', 'terrainglobals'] if s.located else []))
        if not s.located:
            s.func(SAMPLING)
    s.into('vec4 vertexColor', 'vec2 texCoord0', *(['float chunkVisibility'] if s.located else []))
    s.out('vec4 fragColor')
    if s.v < V12111:
        s.add('vec4 color = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;')
    else:
        s.add('vec2 pixelSize = 1.0 / vec2(TextureSize);',
              'vec4 color = UseRgss == 1 ? sampleRGSS(Sampler0, texCoord0, pixelSize) : sampleNearest(Sampler0, texCoord0, pixelSize);',
              'color *= vertexColor;',
              *([] if s.v == V264 else ['// A chunk that has just come into view fades in from the fog.', 'color = mix(vec4(FogColor.rgb, FogColor.a * color.a), color, %s);' % ('chunkVisibility' if s.located else 'ChunkVisibility')]))
    s.add('#ifdef ALPHA_CUTOUT', *cutoff('ALPHA_CUTOUT'), '#endif')
    if s.v < V264:
        s.add('fragColor = %s;' % s.fogged())
    else:
        s.add('// A chunk that has just come into view fades in from the fog, which has no strength of its own here.',
              'float seen = (%s) * chunkVisibility;' % s.unfogged(), 'fragColor = vec4(mix(FogColor.rgb, color.rgb, seen), color.a);')


core('terrain', V1214, V264, terrain_v, terrain_f)


def crumbling_v(s):
    s.camera()
    s.into('vec3 Position', 'vec4 Color', 'vec2 UV0', '%s UV2' % ('ivec2' if s.v >= V261 else 'vec2'), *(['vec3 Normal'] if s.v <= V1201 else []))
    if s.new:
        s.fog_out()
    s.out('vec4 vertexColor', 'vec2 texCoord0', *(['vec2 texCoord2'] if s.v < V261 else []))
    s.place()
    if s.new:
        s.fog_distance()
    s.add('vertexColor = Color;', 'texCoord0 = UV0;', *(['texCoord2 = UV2;'] if s.v < V261 else []))
    s.normal_out()


def crumbling_f(s):
    s.uni('sampler2D Sampler0')
    if s.new:
        s.fog_in()
    s.tint()
    s.into('vec4 vertexColor', 'vec2 texCoord0', *(['vec2 texCoord2'] if s.v < V261 else []), *(['vec4 normal'] if s.v <= V1201 else []))
    s.out('vec4 fragColor')
    s.add('vec4 color = texture(Sampler0, texCoord0) * vertexColor;', *cutoff('0.1'), 'color *= ColorModulator;', 'fragColor = %s;' % (s.fogged() if s.new else 'color'))


core('rendertype_crumbling', vertex=crumbling_v, fragment=crumbling_f)


# ---- mobs and items

SHADED = 'minecraft_mix_light(Light0_Direction, Light1_Direction, Normal, Color)'


def lights(s):
    s.use('light')
    if not s.new:
        s.uni('vec3 Light0_Direction', 'vec3 Light1_Direction')


def old_entity_v(kind):
    """1.17 to 1.21.1. A mob's light and overlay (a hurt one's red) go on in the fragment shader; armor's and an item's light is in the color."""
    def make(s):
        s.camera()
        lights(s)
        s.uni('sampler2D Sampler2', *(['sampler2D Sampler1'] if kind == 'mob' else []))
        s.into('vec3 Position', 'vec4 Color', 'vec2 UV0', '%s UV1' % ('ivec2' if kind == 'mob' else 'vec2'), 'ivec2 UV2', 'vec3 Normal')
        s.fog_out()
        s.place()
        s.fog_distance('Position' if kind == 'armor' else rotated(s))
        if kind == 'mob':
            s.out('vec4 vertexColor', 'vec4 lightMapColor', 'vec4 overlayColor', 'vec2 texCoord0')
            s.add('vertexColor = %s;' % SHADED, 'lightMapColor = %s;' % lit(s), 'overlayColor = texelFetch(Sampler1, UV1, 0);', 'texCoord0 = UV0;')
        else:
            s.out('vec4 vertexColor', 'vec2 texCoord0', 'vec2 texCoord1', *(['vec2 texCoord2'] if kind == 'item' else []))
            s.add('vertexColor = %s * %s;' % (SHADED, lit(s)), 'texCoord0 = UV0;', 'texCoord1 = UV1;', *(['texCoord2 = vec2(UV2);'] if kind == 'item' else []))
        s.normal_out()
    return make


OVERLAY = 'color.rgb = mix(overlayColor.rgb, color.rgb, overlayColor.a);'


def old_entity_f(limit):
    def make(s):
        s.uni('sampler2D Sampler0')
        s.fog_in()
        s.tint()
        s.into('vec4 vertexColor', 'vec4 lightMapColor', 'vec4 overlayColor', 'vec2 texCoord0', *(['vec4 normal'] if s.v <= V1201 else []))
        s.out('vec4 fragColor')
        s.add('vec4 color = texture(Sampler0, texCoord0);', *(cutoff(limit) if limit else []), 'color *= vertexColor * ColorModulator;', OVERLAY, 'color *= lightMapColor;',
              'fragColor = %s;' % s.fogged())
    return make


for mob, clear in (('solid', None), ('cutout', '0.1'), ('cutout_no_cull', '0.1'), ('translucent', '0.1')):
    core('rendertype_entity_' + mob, V117, V1211, old_entity_v('mob'), old_entity_f(clear))
core('rendertype_armor_cutout_no_cull', V117, V1211, old_entity_v('armor'), picture_f(extra=('vec2 texCoord1', 'vec4 normal')))
core('rendertype_entity_translucent_cull', V117, V1211, old_entity_v('item'), picture_f(extra=('vec2 texCoord1', 'vec4 normal')))
core('rendertype_item_entity_translucent_cull', V117, V12111, old_entity_v('item'), picture_f(extra=('vec2 texCoord1', 'vec4 normal')))


def entity_io(s, way):
    """A mob's colors between the two stages; since 1.21.9 thin parts may have one for each side."""
    if s.v >= V12110:
        s.decl.append('#ifdef PER_FACE_LIGHTING')
        s.io(way, 'vec4', 'vertexPerFaceColorBack', 2)
        s.io(way, 'vec4', 'vertexPerFaceColorFront', 3)
        s.decl.append('#else')
    s.io(way, 'vec4', 'vertexColor', 2)
    if s.v >= V12110:
        s.decl.append('#endif')
    for at, (type, name, unless) in enumerate((('vec4', 'lightMapColor', 'EMISSIVE'), ('vec4', 'overlayColor', 'NO_OVERLAY'), ('vec2', 'texCoord0', None)), 4):
        if unless and s.v >= V261:
            s.decl.append('#ifndef ' + unless)
        s.io(way, type, name, at)
        if unless and s.v >= V261:
            s.decl.append('#endif')


def entity_v(s):
    s.camera()
    lights(s)
    if not s.new:
        s.uni('mat4 TextureMat')
    s.into('vec3 Position', 'vec4 Color', 'vec2 UV0', 'ivec2 UV1', 'ivec2 UV2', 'vec3 Normal')
    s.uni('sampler2D Sampler1', 'sampler2D Sampler2')
    s.fog_out()
    entity_io(s, 'out')
    s.place()
    s.fog_distance()
    if s.v >= V12110:
        s.add('#ifdef PER_FACE_LIGHTING', 'vec2 facing = minecraft_compute_light(Light0_Direction, Light1_Direction, Normal);',
              'vertexPerFaceColorFront = minecraft_mix_light_separate(facing, Color);', 'vertexPerFaceColorBack = minecraft_mix_light_separate(-facing, Color);',
              '#elif defined(NO_CARDINAL_LIGHTING)')
    else:
        s.add('#ifdef NO_CARDINAL_LIGHTING')
    s.add('vertexColor = Color;', '#else', 'vertexColor = %s;' % SHADED, '#endif')
    options = s.v >= V261
    s.add(*(['#ifndef EMISSIVE'] if options else []), 'lightMapColor = %s;' % lit(s), *(['#endif', '#ifndef NO_OVERLAY'] if options else []),
          'overlayColor = texelFetch(Sampler1, UV1, 0);', *(['#endif'] if options else []),
          '#ifdef APPLY_TEXTURE_MATRIX', 'texCoord0 = (TextureMat * vec4(UV0, 0.0, 1.0)).xy;', '#else', 'texCoord0 = UV0;', '#endif')


def entity_f(s):
    s.uni('sampler2D Sampler0')
    s.fog_in()
    s.tint()
    entity_io(s, 'in')
    s.out('vec4 fragColor')
    s.add('vec4 color = texture(Sampler0, texCoord0);', '#ifdef ALPHA_CUTOUT', *cutoff('ALPHA_CUTOUT'), '#endif')
    if s.v >= V12110:
        s.add('#ifdef PER_FACE_LIGHTING', 'color *= gl_FrontFacing ? vertexPerFaceColorFront : vertexPerFaceColorBack;', '#else', 'color *= vertexColor;', '#endif')
    else:
        s.add('color *= vertexColor;')
    s.add('color *= ColorModulator;', '#ifndef NO_OVERLAY', OVERLAY, '#endif', '#ifndef EMISSIVE', 'color *= lightMapColor;', '#endif', 'fragColor = %s;' % s.fogged())


core('entity', V1214, V264, entity_v, entity_f)


def item_v(s):
    whole = s.v >= V262
    s.camera()
    lights(s)
    s.into('vec3 Position', 'vec4 Color', 'vec2 UV0', 'ivec2 UV1', 'ivec2 UV2')
    s.io('in', 'vec3', 'Normal', 6)
    s.uni('sampler2D Sampler2', *(['sampler2D Sampler1'] if whole else []))
    s.fog_out()
    s.out('vec4 vertexColor', *(['vec4 lightMapColor', 'vec4 overlayColor'] if whole else []), 'vec2 texCoord0')
    s.place()
    s.fog_distance()
    if whole:
        s.add('vertexColor = %s;' % SHADED, 'lightMapColor = %s;' % lit(s), 'overlayColor = texelFetch(Sampler1, UV1, 0);')
    else:
        s.add('vertexColor = %s * %s;' % (SHADED, lit(s)))
    s.add('texCoord0 = UV0;')


def item_f(s):
    whole = s.v >= V262
    s.uni('sampler2D Sampler0')
    s.fog_in()
    s.tint()
    s.into('vec4 vertexColor', *(['vec4 lightMapColor', 'vec4 overlayColor'] if whole else []), 'vec2 texCoord0')
    s.out('vec4 fragColor')
    s.add('vec4 color = texture(Sampler0, texCoord0);', '#ifdef ALPHA_CUTOUT', *cutoff('ALPHA_CUTOUT'), '#endif', 'color *= vertexColor * ColorModulator;',
          *([OVERLAY, 'color *= lightMapColor;'] if whole else []), 'fragColor = %s;' % s.fogged())


core('item', V261, V264, item_v, item_f)


def glint_v(s):
    s.camera()
    if not s.new:
        s.uni('mat4 TextureMat')
    s.into('vec3 Position', 'vec2 UV0')
    s.fog_out()
    s.out('vec2 texCoord0')
    s.place()
    s.fog_distance(rotated(s))
    s.add('texCoord0 = (TextureMat * vec4(UV0, 0.0, 1.0)).xy;')


def glint_f(s):
    s.uni('sampler2D Sampler0')
    s.fog_in(False)
    s.tint()
    if s.new:
        s.use('globals')
    elif s.v >= V1201:
        s.uni('float GlintAlpha')
    s.into('vec2 texCoord0')
    s.out('vec4 fragColor')
    s.add('vec4 color = texture(Sampler0, texCoord0) * ColorModulator;', *cutoff('0.1'),
          '// The shine is added to what is there, so it fades to black.',
          'float strength = %s;' % (s.unfogged() if s.v == V117 else '(%s) * GlintAlpha' % s.unfogged()),
          'fragColor = vec4(color.rgb * strength, color.a);')


core('rendertype_glint', V117, V1211, glint_v, glint_f)
core('rendertype_entity_glint', V117, V1211, glint_v, glint_f)
core('glint', V1214, V264, glint_v, glint_f)


# ---- text

def in_world(s):
    return '#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)' if s.v < V264 else '#ifdef AFFECTED_BY_FOG_AND_LIGHT'


def text_v(s):
    late = s.v >= V262
    s.camera()
    s.into('vec3 Position', 'vec4 Color', 'vec2 UV0', 'ivec2 UV2')
    s.uni('sampler2D Sampler2')
    s.fog_out()
    s.out('vec4 vertexColor', 'vec2 texCoord0')
    s.place()
    s.fog_distance(rotated(s))
    s.add('texCoord0 = UV0;', 'vertexColor = Color;')
    s.add(*([in_world(s)] if late else []), 'vertexColor *= %s;' % lit(s), *(['#endif'] if late else []))


def text_f(s):
    if s.v < V262:
        return picture_f()(s)
    s.uni('sampler2D Sampler0')
    s.fog_in()
    s.tint()
    s.into(*COLOR_FIRST)
    s.out('vec4 fragColor')
    tinted = ['color *= ColorModulator;'] + cutoff('0.1')
    s.add('vec4 color = texture(Sampler0, texCoord0);', '#ifdef IS_GRAYSCALE', 'color = color.rrrr;', '#endif', 'color *= vertexColor;',
          *(['#ifdef IS_SEE_THROUGH'] + tinted[1:] + tinted[:1] + ['#else'] + tinted + ['#endif'] if s.v == V262 else tinted), in_world(s), 'color = %s;' % s.fogged(), '#endif', 'fragColor = color;')


core('rendertype_text', V117, V261, text_v, text_f)
core('text', V262, V264, text_v, text_f)


# ---- single things

def shadow_v(s):
    s.camera()
    s.into('vec3 Position', 'vec4 Color', 'vec2 UV0')
    s.fog_out()
    s.out('vec4 vertexColor', 'vec2 texCoord0')
    s.place()
    s.fog_distance(rotated(s))
    s.add('vertexColor = Color;', 'texCoord0 = UV0;')


def shadow_f(s):
    s.uni('sampler2D Sampler0')
    s.fog_in()
    s.tint()
    s.into(*COLOR_FIRST)
    s.out('vec4 fragColor')
    s.add('// The picture is one round spot: no second one beside it.', 'vec4 color = texture(Sampler0, clamp(texCoord0, 0.0, 1.0)) * vertexColor * ColorModulator;',
          'fragColor = %s;' % s.fogged())


core('rendertype_entity_shadow', vertex=shadow_v, fragment=shadow_f)


def lightning_v(s):
    s.camera()
    s.into('vec3 Position', 'vec4 Color')
    s.fog_out()
    s.out('vec4 vertexColor')
    s.place()
    s.fog_distance(rotated(s))
    s.add('vertexColor = Color;')


def lightning_f(s):
    s.fog_in(False)
    s.tint()
    s.into('vec4 vertexColor')
    s.out('vec4 fragColor')
    s.add('fragColor = vertexColor * ColorModulator * (%s);' % s.unfogged())


core('rendertype_lightning', vertex=lightning_v, fragment=lightning_f)


def leash_v(s):
    s.camera()
    if not s.new:
        s.uni('vec4 ColorModulator')
    s.into('vec3 Position', 'vec4 Color', 'ivec2 UV2')
    s.uni('sampler2D Sampler2')
    s.fog_out()
    s.io('out', 'vec4', 'vertexColor', flat=True)
    s.place()
    s.fog_distance(rotated(s))
    s.add('vertexColor = Color * ColorModulator * %s;' % lit(s))


def leash_f(s):
    s.fog_in()
    s.io('in', 'vec4', 'vertexColor', flat=True)
    s.out('vec4 fragColor')
    s.add('fragColor = %s;' % s.fogged('vertexColor'))


core('rendertype_leash', vertex=leash_v, fragment=leash_f)


def beam_f(s):
    s.uni('sampler2D Sampler0')
    s.use('fog')
    if s.new:
        s.use('dynamictransforms', *(['projection'] if s.v < V262 else []))
    else:
        s.uni('vec4 ColorModulator', 'mat4 ProjMat', 'float FogStart', 'float FogEnd', 'vec4 FogColor')
    s.into(*COLOR_FIRST)
    s.out('vec4 fragColor')
    s.add('vec4 color = texture(Sampler0, texCoord0) * vertexColor * ColorModulator;',
          '// A beam is a few huge faces, so the distance comes from each pixel\'s depth, not from the corners.')
    s.add('float away = %s;' % ('ProjMat[3].z / (2.0 * gl_FragCoord.z - 1.0 + ProjMat[2].z)' if s.v < V262 else '1.0 / gl_FragCoord.w'))
    if s.new:
        s.add('fragColor = apply_fog(color, away, away, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);')
    else:
        s.add('fragColor = linear_fog(color, away, FogStart, FogEnd, FogColor);')


core('rendertype_beacon_beam', vertex=flat_vertex(True, True, color_first=True), fragment=beam_f)


class JavaRandom:
    """java.util.Random, for the colors below."""

    def __init__(self, seed):
        self.s = (seed ^ 0x5DEECE66D) & ((1 << 48) - 1)

    def next_float(self):
        self.s = (self.s * 0x5DEECE66D + 0xB) & ((1 << 48) - 1)
        return (self.s >> 24) / float(1 << 24)


def portal_colors():
    """The layers' colors, by the rule 1.12.2 draws its end portals with (TileEntityEndPortalRenderer, seed 31100)."""
    r, out = JavaRandom(31100), []
    for layer in range(16):
        strength = 0.15 if layer == 0 else 2.0 / (18 - layer)
        out.append(tuple((r.next_float() * 0.5 + least) * strength for least in (0.1, 0.4, 0.5)))
    return out


def portal_v(s):
    s.camera()
    s.use('projection')
    s.into('vec3 Position')
    s.out('vec4 texProj0')
    s.place()
    s.add('texProj0 = projection_from_position(gl_Position);')
    if s.v >= V1215:
        s.fog_out()
        s.fog_distance()


def portal_f(s):
    s.use('matrix')
    s.uni('sampler2D Sampler0', 'sampler2D Sampler1')
    if s.new:
        s.use('globals')
    else:
        s.uni('float GameTime', *(['int EndPortalLayers'] if s.v <= V1214 else []))
    s.into('vec4 texProj0')
    if s.v >= V1215:
        s.fog_in()
    s.out('vec4 fragColor')
    s.func('// How each layer is tinted, the one at the back first.\nconst vec3[] TINTS = vec3[](\n' + ',\n'.join('    vec3(%.6f, %.6f, %.6f)' % c for c in portal_colors())
           + '\n);')
    s.func('''
// Where a layer of the star picture shows at this place on the screen: drifting with the time, scaled and turned by its number.
vec4 layerPlace(vec4 screen, float number) {
    vec2 drift = vec2(17.0 / number, (2.0 + number / 1.5) * GameTime * 1.5);
    float turn = radians((number * number * 4321.0 + number * 9.0) * 2.0);
    float size = 9.0 - number * 0.5;
    vec2 at = (screen.xy * size) * mat2_rotate_z(turn);
    return vec4((at + screen.w * drift) * 0.5 + screen.w * 0.25, screen.zw);
}''')
    s.add('vec3 color = textureProj(Sampler0, texProj0).rgb * TINTS[0];', 'for (int i = 0; i < %s; i++) {' % ('EndPortalLayers' if s.v <= V1214 else 'PORTAL_LAYERS'),
          '    color += textureProj(Sampler1, layerPlace(texProj0, float(i + 1))).rgb * TINTS[i];', '}',
          'fragColor = vec4(color, 1.0);' if s.v <= V1214 else 'fragColor = %s;' % s.fogged('vec4(color, 1.0)'))


core('rendertype_end_portal', vertex=portal_v, fragment=portal_f)


def lines_v(s):
    if s.new:
        s.use('globals')
    s.camera()
    s.into('vec3 Position', 'vec4 Color', 'vec3 Normal', *(['float LineWidth'] if s.v >= V12111 else []))
    if not s.new:
        s.uni('float LineWidth', 'vec2 ScreenSize')
    s.fog_out()
    s.out('vec4 vertexColor')
    s.add('// The line\'s place and where it heads on the screen, a little nearer than the block it lies on.',
          'const float NEARER = 255.0 / 256.0;',
          'vec4 here = ProjMat * vec4((ModelViewMat * vec4(Position, 1.0)).xyz * NEARER, 1.0);',
          'vec4 there = ProjMat * vec4((ModelViewMat * vec4(Position + Normal, 1.0)).xyz * NEARER, 1.0);',
          'vec2 along = normalize((there.xy / there.w - here.xy / here.w) * ScreenSize);',
          '// Two corners at each end, half the width to either side, always the same way round.',
          'vec2 aside = vec2(-along.y, along.x) * LineWidth / ScreenSize;',
          'aside = aside.x < 0.0 ? -aside : aside;',
          'if (%s %% 2 != 0) {' % s.index, '    aside = -aside;', '}',
          'gl_Position = vec4(here.xy + aside * here.w, here.zw);')
    s.fog_distance()
    s.add('vertexColor = Color;')


def lines_f(s):
    s.fog_in()
    s.tint()
    s.into('vec4 vertexColor')
    s.out('vec4 fragColor')
    s.add('fragColor = %s;' % s.fogged('vertexColor * ColorModulator'))


core('rendertype_lines', vertex=lines_v, fragment=lines_f)


# ---- passes over the whole screen

def triangle(s):
    s.out('vec2 texCoord')
    if s.v == V264:
        s.use('fullscreen_triangle')
        s.add('texCoord = fullscreen_triangle_position() * 0.5 + 0.5;')
    else:
        s.add('// A triangle twice as wide and high as the screen: (0, 0), (2, 0), (0, 2).',
              'texCoord = vec2(%s == 1 ? 2.0 : 0.0, %s == 2 ? 2.0 : 0.0);' % (s.index, s.index))
    s.add('gl_Position = vec4(texCoord * 2.0 - 1.0, 0.0, 1.0);')


core('screenquad', V12110, V263, triangle)
core('screentriangle', V264, V264, triangle)


def blit_screen_v(s):
    s.into('vec3 Position')
    s.out('vec2 texCoord')
    s.add('// The corners come as 0 or 1.', 'gl_Position = vec4(Position.xy * 2.0 - 1.0, 0.0, 1.0);', 'texCoord = Position.xy;')


core('blit_screen', V1211, V1218, blit_screen_v)

CURVE = '''
// Light falls off faster than its level: 15 is full, 7 about a fifth.
float curve(float level) {
    return level / (4.0 - 3.0 * level);
}'''


LIFTED = '''
// The brightness setting lifts the dark and keeps the color.
vec3 lifted(vec3 color) {
    float most = max(color.r, max(color.g, color.b));
    float left = 1.0 - most;
    return most > 0.0 ? color * ((1.0 - left * left * left * left) / most) : color;
}'''


def lightmap_settings(s, *members):
    if s.new:
        s.decl.append('layout(std140) uniform LightmapInfo {\n%s\n} lightmapInfo;' % '\n'.join('    %s;' % m for m in members))
        return 'lightmapInfo.'
    s.uni(*members)
    return ''


def lightmap_f(s):
    s.into('vec2 texCoord')
    s.out('vec4 fragColor')
    s.func(CURVE)
    if s.v >= V261:
        i = lightmap_settings(s, 'float SkyFactor', 'float BlockFactor', 'float NightVisionFactor', 'float DarknessScale', 'float BossOverlayWorldDarkeningFactor',
                              'float BrightnessFactor', 'vec3 BlockLightTint', 'vec3 SkyLightColor', 'vec3 AmbientColor', 'vec3 NightVisionColor')
        s.func(LIFTED)
        s.add('// Block light along the picture, sky light up it, 16 levels each.', 'vec2 level = floor(texCoord * 16.0) / 15.0;',
              'float block = curve(level.x) * I.BlockFactor;', 'float sky = curve(level.y) * I.SkyFactor;',
              'vec3 color = max(I.AmbientColor, I.NightVisionColor * I.NightVisionFactor) + I.SkyLightColor * sky;',
              '// A torch\'s own tint shows most at middle levels.', 'float middle = 2.0 * level.x - 1.0;',
              'color += mix(I.BlockLightTint, vec3(1.0), 0.9 * middle * middle) * block;',
              'color *= mix(vec3(1.0), vec3(0.7, 0.6, 0.6), I.BossOverlayWorldDarkeningFactor);',
              'color = clamp(color - I.DarknessScale, 0.0, 1.0);', 'fragColor = vec4(mix(color, lifted(color), I.BrightnessFactor), 1.0);')
        s.body = [l.replace('I.', i) for l in s.body]
        return
    first = ['float AmbientLightFactor', 'float SkyFactor', 'float BlockFactor']
    rest = ['float NightVisionFactor', 'float DarknessScale', 'float DarkenWorldFactor', 'float BrightnessFactor', 'vec3 SkyLightColor']
    end = s.v < V12110
    i = lightmap_settings(s, *first, *(['int UseBrightLightmap'] if end else []), *rest, *([] if end else ['vec3 AmbientColor']))
    s.func(LIFTED if not end else '''
// The brightness setting lifts the dark and leaves black and white.
vec3 lifted(vec3 color) {
    vec3 left = 1.0 - color;
    return 1.0 - left * left * left * left;
}''')
    s.add('// Block light along the picture, sky light up it, 16 levels each.', 'vec2 level = floor(texCoord * 16.0) / 15.0;')
    if end:
        s.add('float block = mix(curve(level.x), 1.0, I.AmbientLightFactor) * I.BlockFactor;', 'float sky = mix(curve(level.y), 1.0, I.AmbientLightFactor) * I.SkyFactor;')
    else:
        s.add('float block = curve(level.x) * I.BlockFactor;', 'float sky = curve(level.y) * I.SkyFactor;')
    s.add('// A torch is yellow where it is weak and white up close.', 'vec3 color = block * vec3(1.0, (block * 0.6 + 0.4) * 0.6 + 0.4, block * block * 0.6 + 0.4);')
    day = ['color = mix(color + I.SkyLightColor * sky, vec3(0.75), 0.04);']
    dark = 'color *= mix(vec3(1.0), vec3(0.7, 0.6, 0.6), I.DarkenWorldFactor);'
    if end:
        s.add('if (I.UseBrightLightmap != 0) {', '    // the End', '    color = clamp(mix(color, vec3(0.99, 1.12, 1.0), 0.25), 0.0, 1.0);', '} else {',
              *('    ' + l for l in day + [dark]), '}')
    else:
        s.add('color = mix(color, I.AmbientColor, I.AmbientLightFactor);', *day, 'bool overworld = I.AmbientLightFactor == 0.0;', 'if (overworld) {', '    ' + dark, '}')
    s.add('// Night vision: as bright as can be without changing the color.', 'float most = max(color.r, max(color.g, color.b));',
          'if (I.NightVisionFactor > 0.0 && most < 1.0) {', '    color = mix(color, color / most, I.NightVisionFactor);', '}',
          'if (%s) {' % ('I.UseBrightLightmap == 0' if end else 'overworld'), '    color -= I.DarknessScale;', '}', 'color = clamp(color, 0.0, 1.0);',
          'color = mix(color, lifted(color), I.BrightnessFactor);', 'fragColor = vec4(mix(color, vec3(0.75), 0.04), 1.0);')
    s.body = [l.replace('I.', i) for l in s.body]


core('lightmap', V1214, V264, fragment=lightmap_f)


# ---- effects over the screen: shaders/program to 1.21.1, shaders/post since

def post(name, vertex=None, fragment=None, since=V117, until=V264):
    for ext, make in (('vsh', vertex), ('fsh', fragment)):
        if make:
            if since <= V1211:
                stage('shaders/program/%s.%s' % (name, ext), make, since, min(until, V1211))
            stage('shaders/post/%s.%s' % (name, ext), make, max(since, V1214), until)


def screen(s):
    """The picture so far."""
    name = 'DiffuseSampler' if s.v <= V1211 else 'InSampler'
    s.uni('sampler2D ' + name)
    s.into('vec2 texCoord')
    return name


def settings(s, name, *members):
    """Settings of one pass: plain to 1.21.5, a block since."""
    if s.new:
        s.block(name, *members)
    else:
        s.uni(*members)


def sizes(s, *old):
    if s.new:
        s.block('SamplerInfo', 'vec2 OutSize', 'vec2 InSize')
    else:
        s.uni(*('vec2 ' + o for o in old))


def corners(s, *old):
    """To 1.21.8 the target's corners come in: in pixels to 1.21.4, as 0 or 1 since."""
    if s.new:
        s.use('projection')
    else:
        s.uni('mat4 ProjMat')
    s.into('vec4 Position')
    sizes(s, *old)
    s.out('vec2 texCoord')
    pixels = s.v <= V1214
    s.add('texCoord = %s;' % ('Position.xy / OutSize' if pixels else 'Position.xy'),
          'gl_Position = vec4((ProjMat * vec4(%s, 0.0, 1.0)).xy, 0.2, 1.0);' % ('Position.xy' if pixels else 'Position.xy * OutSize'))


def plain_v(s):
    corners(s, 'OutSize')


def texel_v(s):
    corners(s, 'InSize', 'OutSize')
    s.out('vec2 oneTexel')
    s.add('oneTexel = 1.0 / InSize;')


def blur_v(s):
    corners(s, 'InSize', 'OutSize')
    settings(s, 'BlurConfig', *(['vec2 BlurDir', 'float Radius'] if s.new else ['vec2 BlurDir']))
    s.out('vec2 sampleStep')
    s.add('sampleStep = BlurDir / InSize;')


def rotscale_v(s):
    """One of a spider's eyes: the picture turned, scaled and moved."""
    if s.v <= V1218:
        corners(s, 'OutSize')
    else:
        sizes(s)
        triangle(s) if s.v < V264 else (s.out('vec2 texCoord'), s.add(
            'texCoord = vec2(%s == 1 ? 2.0 : 0.0, %s == 2 ? 2.0 : 0.0);' % (s.index, s.index), 'gl_Position = vec4(texCoord * 2.0 - 1.0, 0.0, 1.0);'))
    settings(s, 'RotScaleConfig', 'vec2 InScale', 'vec2 InOffset', 'float InRotation')
    s.out('vec2 scaledCoord')
    s.add('float turn = radians(InRotation);', 'mat2 turned = mat2(cos(turn), sin(turn), -sin(turn), cos(turn));', 'scaledCoord = turned * texCoord * InScale + InOffset;')


def blit_f(s):
    t = screen(s)
    settings(s, 'BlitConfig', 'vec4 ColorModulate')
    s.out('vec4 fragColor')
    s.add('fragColor = texture(%s, texCoord) * ColorModulate;' % t)


def invert_v(s):
    if s.v <= V1214:
        return plain_v(s)
    corners(s, 'OutSize', 'InSize')
    s.add('// This one is upside down.', 'vec2 share = OutSize / InSize;', 'texCoord = vec2(texCoord.x, 1.0 - texCoord.y) * share;')


def invert_f(s):
    t = screen(s)
    settings(s, 'InvertConfig', 'float InverseAmount')
    s.out('vec4 fragColor')
    s.add('vec3 color = texture(%s, texCoord).rgb;' % t, '// Each color toward its opposite, as far as the setting says.',
          'fragColor = vec4(mix(color, 1.0 - color, InverseAmount), 1.0);')


def sobel_f(s):
    """Where a glowing mob's shape begins and ends: a line of its own color there."""
    t = screen(s)
    if s.v <= V1218:
        s.into('vec2 oneTexel')
    else:
        sizes(s)
        s.add('vec2 oneTexel = 1.0 / InSize;')
    s.out('vec4 fragColor')
    s.add('vec4 here = texture(%s, texCoord);' % t, 'float edge = 0.0;', 'vec3 color = here.rgb * here.a;', 'for (int i = 0; i < 4; i++) {',
          '    float way = i % 2 == 0 ? -1.0 : 1.0;', '    vec4 beside = texture(%s, texCoord + oneTexel * (i < 2 ? vec2(way, 0.0) : vec2(0.0, way)));' % t,
          '    edge += abs(here.a - beside.a);', '    color += beside.rgb * beside.a;', '}', 'fragColor = vec4(color * 0.2, min(edge, 1.0));')


def convolve_f(s):
    t = screen(s)
    if s.v <= V1214:
        s.uni('vec3 Gray', 'vec3 RedMatrix', 'vec3 GreenMatrix', 'vec3 BlueMatrix', 'vec3 Offset', 'vec3 ColorScale', 'float Saturation')
    else:
        settings(s, 'ColorConfig', 'vec3 RedMatrix', 'vec3 GreenMatrix', 'vec3 BlueMatrix')
        s.func('const vec3 Gray = vec3(0.3, 0.59, 0.11);\nconst float Saturation = 1.8;')
    s.out('vec4 fragColor')
    s.add('vec3 old = texture(%s, texCoord).rgb;' % t, '// Each new color is a mix of the old three.',
          'vec3 color = vec3(dot(old, RedMatrix), dot(old, GreenMatrix), dot(old, BlueMatrix));', *(['color = color * ColorScale + Offset;'] if s.v <= V1214 else []),
          '// Away from its own gray: above 1 stronger, below 1 paler.', 'float gray = dot(color, Gray);', 'fragColor = vec4(gray + (color - gray) * Saturation, 1.0);')


def bits_f(s):
    t = screen(s)
    sizes(s, 'InSize')
    if s.v <= V1214:
        s.uni('float Resolution', 'float Saturation', 'float MosaicSize')
    else:
        settings(s, 'BitsConfig', 'float Resolution', 'float MosaicSize')
        s.func('const float Saturation = 1.5;')
    s.out('vec4 fragColor')
    s.add('// The picture in blocks of MosaicSize pixels, its colors in Resolution steps.', 'vec2 blocks = InSize / MosaicSize;',
          'vec3 color = texture(%s, floor(texCoord * blocks) / blocks).rgb;' % t, 'color -= fract(color * Resolution) / Resolution;',
          'float gray = dot(color, vec3(0.3, 0.59, 0.11));', 'fragColor = vec4(gray + (color - gray) * Saturation, 1.0);')


def blur_step(s):
    """How far one pixel along the blur is."""
    if s.v <= V1218:
        s.into('vec2 sampleStep')
    if s.v >= V12110:
        sizes(s)
    if s.new:
        settings(s, 'BlurConfig', 'vec2 BlurDir', 'float Radius')
    if s.v >= V12110:
        s.add('vec2 sampleStep = BlurDir / InSize;')


def box_blur_f(s):
    t = screen(s)
    blur_step(s)
    if s.new:
        s.use('globals')
        reach = 'Radius >= 0.5 ? round(Radius) : float(MenuBlurRadius)'
    else:
        s.uni('float Radius', *(['float RadiusMultiplier'] if s.v <= V1214 else []))
        reach = 'round(Radius * RadiusMultiplier)' if s.v <= V1214 else 'round(Radius)'
    s.out('vec4 fragColor')
    s.add('float reach = %s;' % reach, '// Between two pixels the picture is already their average, so every second place does; the last pixel is alone.',
          'vec4 sum = texture(%s, texCoord + sampleStep * reach) * 0.5;' % t, 'for (float at = 0.5 - reach; at <= reach; at += 2.0) {',
          '    sum += texture(%s, texCoord + sampleStep * at);' % t, '}', 'fragColor = sum / (reach + 0.5);')


def outline_blur_f(s):
    t = screen(s)
    blur_step(s)
    s.out('vec4 fragColor')
    s.add('// Five pixels: two pairs and one alone. The color is their average, the line stays as strong as all of them together.',
          'vec4 sum = texture(%s, texCoord - sampleStep * 1.5) + texture(%s, texCoord + sampleStep * 0.5) + texture(%s, texCoord + sampleStep * 2.0) * 0.5;' % (t, t, t),
          'fragColor = vec4(sum.rgb / 2.5, sum.a);')


def spider_f(s):
    t = screen(s)
    s.into('vec2 scaledCoord')
    s.uni('sampler2D BlurSampler')
    settings(s, 'SpiderConfig', 'vec4 Scissor', 'vec4 Vignette')
    s.out('vec4 fragColor')
    s.func('''
// One side of the eye. Past its edge only the blurred picture; from the edge to the rim's inner side the view comes in.
vec3 side(vec3 view, vec3 behind, float place, float edge, float inner) {
    float way = sign(inner - edge);
    return (inner - place) * way > 0.0 ? mix(behind, view, (edge - place) / (edge - inner)) : view;
}''')
    s.add('vec3 behind = texture(BlurSampler, texCoord).rgb;', 'vec3 view = texture(%s, scaledCoord).rgb;' % t,
          'if (any(lessThan(scaledCoord, Scissor.xy)) || any(greaterThan(scaledCoord, Scissor.zw))) {', '    view = behind;', '}',
          'view = side(view, behind, scaledCoord.x, Scissor.x, Vignette.x);', 'view = side(view, behind, scaledCoord.y, Scissor.y, Vignette.y);',
          'view = side(view, behind, scaledCoord.x, Scissor.z, Vignette.z);', 'view = side(view, behind, scaledCoord.y, Scissor.w, Vignette.w);', 'fragColor = vec4(view, 1.0);')


post('blit', plain_v, None, until=V1218)
post('blit', None, blit_f)
post('invert', invert_v, None, until=V1218)
post('invert', None, invert_f)
post('screenquad', plain_v, None, until=V1218)
post('sobel', texel_v, None, until=V1218)
post('blur', blur_v, None, since=V1211, until=V1218)
post('rotscale', rotscale_v, None)
post('entity_sobel', None, sobel_f)
post('color_convolve', None, convolve_f)
post('bits', None, bits_f)
post('box_blur', None, box_blur_f, since=V1211)
post('entity_outline_box_blur', None, outline_blur_f, since=V1211)
post('spiderclip', None, spider_f)


# ---- what pairs a vertex with a fragment shader, and its settings when a pack says nothing (to 1.21.4)

def data(path, since, until, make):
    put(path, lambda v: json.dumps(make(v), indent=2) + '\n' if since <= v <= until else None)


for path in [p for p in FILES if p.startswith('shaders/core/') and p.endswith('.fsh')]:
    pair = path[len('shaders/core/'):-4]
    if pair not in ('lightmap', 'entity', 'terrain', 'gui', 'glint'):
        put('shaders/core/%s.json' % pair, lambda v, path=path, pair=pair: None if v > V1214 or file(path, v) is None else json.dumps(
            {'vertex': 'core/' + pair, 'fragment': 'core/' + pair} if v == V1214 else {'vertex': pair, 'fragment': pair}, indent=2) + '\n')

data('shaders/core/lightmap.json', V1214, V1214, lambda v: {'vertex': 'core/blit_screen', 'fragment': 'core/lightmap'})
CUTOUT = {'values': {'ALPHA_CUTOUT': '0.1'}}
for names, shader, defines in (
        ('rendertype_gui', 'gui', None), ('rendertype_glint rendertype_entity_glint', 'glint', None), ('rendertype_solid rendertype_translucent', 'terrain', None),
        ('rendertype_cutout rendertype_tripwire', 'terrain', CUTOUT), ('rendertype_cutout_mipped', 'terrain', {'values': {'ALPHA_CUTOUT': '0.5'}}),
        ('rendertype_entity_solid', 'entity', None), ('rendertype_entity_cutout rendertype_entity_cutout_no_cull rendertype_entity_translucent', 'entity', CUTOUT),
        ('rendertype_armor_cutout_no_cull', 'entity', {'values': {'ALPHA_CUTOUT': '0.1'}, 'flags': ['NO_OVERLAY']})):
    for n in names.split():
        data('shaders/core/%s.json' % n, V1214, V1214, lambda v, shader=shader, defines=defines: dict(
            {'vertex': 'core/' + shader, 'fragment': 'core/' + shader}, **({'defines': defines} if defines else {})))


def program(name, vertex, fragment, since=V117, blend=False, samplers=(), **values):
    def make(v):
        old = v <= V1211
        at = '' if old else 'post/'
        o = {'blend': {'func': 'add', 'srcrgb': 'srcalpha' if blend else 'one', 'dstrgb': '1-srcalpha' if blend else 'zero'}} if old else {}
        o.update(vertex=at + vertex, fragment=at + fragment)
        if old:
            o['attributes'] = ['Position']
        o['samplers'] = [{'name': n} for n in (['DiffuseSampler'] if old else ['InSampler'])] + [{'name': n} for n in samplers]
        plain = {'ProjMat': [1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0], 'InSize': [1.0, 1.0], 'OutSize': [1.0, 1.0]}
        o['uniforms'] = [{'name': k, 'type': 'matrix4x4' if k == 'ProjMat' else 'float', 'count': len(x), 'values': x} for k, x in list(plain.items()) + list(values.items())]
        return o
    data('shaders/program/%s.json' % name, since, V1211, make)
    data('shaders/post/%s.json' % name, V1214, V1214, make)


program('blit', 'blit', 'blit', blend=True, ColorModulate=[1.0] * 4)
program('invert', 'blit', 'invert', InverseAmount=[0.0])
program('entity_outline', 'sobel', 'entity_sobel', blend=True)
program('bits', 'sobel', 'bits', blend=True, Resolution=[4.0], Saturation=[1.5], MosaicSize=[8.0])
program('color_convolve', 'sobel', 'color_convolve', Gray=[0.3, 0.59, 0.11], RedMatrix=[1.0, 0.0, 0.0], GreenMatrix=[0.0, 1.0, 0.0], BlueMatrix=[0.0, 0.0, 1.0],
        Offset=[0.0] * 3, ColorScale=[1.0] * 3, Saturation=[1.8])
program('box_blur', 'blur', 'box_blur', since=V1211, BlurDir=[1.0, 1.0], Radius=[5.0], RadiusMultiplier=[1.0])
program('entity_outline_box_blur', 'blur', 'entity_outline_box_blur', since=V1211, BlurDir=[1.0, 1.0])
program('spider', 'rotscale', 'spiderclip', samplers=('BlurSampler',), Time=[0.0], InScale=[1.0, 1.0], InOffset=[0.0, 0.0], InRotation=[0.0], Scissor=[0.0, 0.0, 1.0, 1.0],
        Vignette=[0.0, 0.0, 1.0, 1.0])


# ---- the five effects of today's game, for a pack that changes only a shader of theirs

def step(vertex, fragment, source, target, smooth=False, also=(), **configs):
    inputs = [dict({'sampler_name': 'In', 'target': source}, **({'bilinear': True} if smooth else {}))] + [{'sampler_name': n, 'target': t} for n, t in also]
    kinds = {1: 'float', 2: 'vec2', 3: 'vec3', 4: 'vec4'}
    return {'vertex_shader': vertex, 'fragment_shader': 'minecraft:post/' + fragment, 'inputs': inputs, 'output': target, **({'uniforms': {
        c: [{'name': k, 'type': kinds[len(x) if isinstance(x, list) else 1], 'value': x} for k, x in m.items()] for c, m in configs.items()}} if configs else {})}


TRIANGLE, TURNED, MAIN, OUTLINE = 'minecraft:core/screentriangle', 'minecraft:post/rotscale', 'minecraft:main', 'minecraft:entity_outline'


def blurred(source, over, target, radius, shader='box_blur'):
    return [step(TRIANGLE, shader, a, b, True, BlurConfig={'BlurDir': d, 'Radius': radius}) for a, b, d in ((source, over, [1.0, 0.0]), (over, target, [0.0, 1.0]))]


def copied(source, target, color=(1.0, 1.0, 1.0, 1.0)):
    return step(TRIANGLE, 'blit', source, target, BlitConfig={'ColorModulate': list(color)})


def eye(source, behind, target, scale, offset, turn, scissor, rim):
    return step(TURNED, 'spiderclip', source, target, also=[('Blur', behind)], RotScaleConfig={'InScale': scale, 'InOffset': offset, 'InRotation': turn},
                SpiderConfig={'Scissor': scissor, 'Vignette': rim})


WITH = {'box_blur': 'blur', 'entity_outline_box_blur': 'blur', 'blit': 'blit', 'invert': 'blit', 'entity_sobel': 'sobel', 'bits': 'sobel', 'color_convolve': 'sobel'}


def of_version(p, v):
    """26.4's step as version v writes it: another vertex shader before 26.4, settings without blocks to 1.21.5, a program's name in 1.21.4."""
    p = dict(p)
    name = p['fragment_shader'][len('minecraft:post/'):]
    if v < V264 and p['vertex_shader'] == TRIANGLE:
        p['vertex_shader'] = 'minecraft:core/screenquad' if v >= V12110 else 'minecraft:post/' + WITH[name]
    if v > V1215:
        return p
    plain = [dict(u, values=u['value'] if isinstance(u['value'], list) else [u['value']]) for c in p.pop('uniforms', {}).values() for u in c]
    if name == 'entity_outline_box_blur':                    # its width is in the shader
        plain = [u for u in plain if u['name'] != 'Radius']
    for u in plain:
        del u['value']
        if u['name'] == 'Radius' and u['values'] == [0.0]:   # the game sets it: the menu's blur
            del u['values']
        if v == V1214:
            del u['type']
    if v == V1214:
        plain = [u for u in plain if 'values' in u]
        del p['vertex_shader'], p['fragment_shader']
        p['program'] = 'minecraft:post/' + {'entity_sobel': 'entity_outline', 'spiderclip': 'spider'}.get(name, name)
    if plain:
        p['uniforms'] = plain
    return p


def effect(name, targets, *steps):
    data('post_effect/%s.json' % name, V1214, V264, lambda v: {
        'targets': {t: {} for t in targets}, 'passes': [of_version(p, v) for s in steps for p in (s if isinstance(s, list) else [s])]})


effect('blur', ['swap'], *(blurred(MAIN, 'swap', MAIN, 0.0) for _ in range(3)))
effect('creeper', ['swap'], step(TRIANGLE, 'color_convolve', MAIN, 'swap', ColorConfig={'RedMatrix': [0.0] * 3, 'GreenMatrix': [0.3, 0.59, 0.11], 'BlueMatrix': [0.0] * 3}),
       step(TRIANGLE, 'bits', 'swap', MAIN, BitsConfig={'Resolution': 16.0, 'MosaicSize': 4.0}))
effect('invert', ['swap'], step(TRIANGLE, 'invert', MAIN, 'swap', InvertConfig={'InverseAmount': 0.8}), copied('swap', MAIN))
effect('entity_outline', ['swap'], step(TRIANGLE, 'entity_sobel', OUTLINE, 'swap'), blurred('swap', OUTLINE, 'swap', 2.0, 'entity_outline_box_blur'), copied('swap', OUTLINE))
FULL, SLIT, RIM = [0.0, 0.0, 1.0, 1.0], [0.21, 0.0, 0.79, 1.0], [0.31, 0.1, 0.69, 0.9]
EYE = [2.35, 2.35]
effect('spider', ['large_blur', 'small_blur', 'temp', 'swap'], blurred(MAIN, 'temp', 'large_blur', 15.0), blurred(MAIN, 'temp', 'small_blur', 7.0),
       eye(MAIN, 'large_blur', 'temp', [1.25, 2.0], [-0.125, -0.1], 0.0, FULL, [0.1, 0.1, 0.9, 0.9]),
       eye('small_blur', 'temp', 'swap', [2.35, 4.2], [-1.1, -1.5], -45.0, SLIT, RIM),
       eye('small_blur', 'swap', 'temp', [2.35, 4.2], [0.45, -4.45], 45.0, SLIT, RIM),
       eye('small_blur', 'temp', 'swap', EYE, [-0.385, -1.29], 0.0, FULL, RIM), eye('small_blur', 'swap', 'temp', EYE, [-0.965, -1.29], 0.0, FULL, RIM),
       copied('temp', MAIN, [1.0, 0.8, 0.8, 1.0]))


# ---- three of the five to 1.21.1, which had changed since 1.12.2; the rest are 1.12.2's own

def old_pass(name, source, target, smooth=False, also=(), **values):
    o = {'name': name, 'intarget': source, 'outtarget': target}
    if smooth:
        o['use_linear_filter'] = True
    if also:
        o['auxtargets'] = [{'name': n, 'id': t} for n, t in also]
    if values:
        o['uniforms'] = [{'name': k, 'values': x} for k, x in values.items()]
    return o


def old_blurred(source, over, target, name='box_blur', **values):
    return [old_pass(name, a, b, True, BlurDir=d, **values) for a, b, d in ((source, over, [1.0, 0.0]), (over, target, [0.0, 1.0]))]


def old_effect(name, targets, *steps):
    data('shaders/post/%s.json' % name, V1211, V1211, lambda v: {'targets': targets, 'passes': [p for s in steps for p in (s if isinstance(s, list) else [s])]})


old_effect('blur', ['swap'], *(old_blurred(MAIN, 'swap', MAIN) for _ in range(3)))
old_effect('entity_outline', ['swap', 'final'], old_pass('entity_outline', 'final', 'swap'), old_blurred('swap', 'final', 'swap', 'entity_outline_box_blur'),
           old_pass('blit', 'swap', 'final'))


def old_eye(source, behind, target, scale, offset, turn, scissor, rim):
    return old_pass('spider', source, target, also=[('BlurSampler', behind)], InScale=scale, InOffset=offset, InRotation=turn, Scissor=scissor, Vignette=rim)


old_effect('spider', ['largeBlur', 'smallBlur', 'temp', 'swap'], old_blurred(MAIN, 'temp', 'largeBlur', Radius=[15.0]), old_blurred(MAIN, 'temp', 'smallBlur', Radius=[7.0]),
           old_eye(MAIN, 'largeBlur', 'temp', [1.25, 2.0], [-0.125, -0.1], [0.0], FULL, [0.1, 0.1, 0.9, 0.9]),
           old_eye('smallBlur', 'temp', 'swap', [2.35, 4.2], [-1.1, -1.5], [-45.0], SLIT, RIM), old_eye('smallBlur', 'swap', 'temp', [2.35, 4.2], [0.45, -4.45], [45.0], SLIT, RIM),
           old_eye('smallBlur', 'temp', 'swap', EYE, [-0.385, -1.29], [0.0], FULL, RIM), old_eye('smallBlur', 'swap', 'temp', EYE, [-0.965, -1.29], [0.0], FULL, RIM),
           old_pass('blit', 'temp', MAIN, ColorModulate=[1.0, 0.8, 0.8, 1.0]))


def file(path, v):
    for write in FILES[path]:
        t = write(v)
        if t is not None:
            return t
    return None


def main():
    if os.path.isdir(OUT):
        shutil.rmtree(OUT)
    index, seen = {}, {}
    for v, version in enumerate(VERSIONS):
        index[version] = {}
        for path in sorted(FILES):
            t = file(path, v)
            if t is None:
                continue
            folder = seen.setdefault((path, t), version)    # the same text as in an older version is kept once
            index[version][path] = folder
            if folder == version:
                f = os.path.join(OUT, folder, *path.split('/'))
                os.makedirs(os.path.dirname(f), exist_ok=True)
                with open(f, 'w', encoding='utf-8', newline='\n') as o:
                    o.write(t)
    with open(os.path.join(OUT, 'index.json'), 'w', encoding='utf-8', newline='\n') as o:
        json.dump(index, o, indent=0, sort_keys=True)
        o.write('\n')
    print('%d files for %d versions' % (len(seen), len(VERSIONS)))


if __name__ == '__main__':
    main()
