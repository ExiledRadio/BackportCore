#version 120

// Backport Core: 1.12.2's blit.vsh, mirrored left to right (the posteffect enchantencore:mirror_h).

attribute vec4 Position;

uniform mat4 ProjMat;
uniform vec2 OutSize;

varying vec2 texCoord;

void main(){
    vec4 outPos = ProjMat * vec4(Position.xy, 0.0, 1.0);
    gl_Position = vec4(outPos.xy, 0.2, 1.0);

    texCoord = Position.xy / OutSize;
    texCoord.x = 1.0 - texCoord.x;
    texCoord.y = 1.0 - texCoord.y;
}
