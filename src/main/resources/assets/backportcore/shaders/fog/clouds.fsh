#version 120
// 1.21.6's clouds get thinner with the distance, and are gone at the Cloud Distance: the sky shows through, not a fog color.

uniform float End;

varying vec3 fromCamera;

void main() {
    gl_FragColor = vec4(gl_Color.rgb, gl_Color.a * clamp(1.0 - length(fromCamera) / End, 0.0, 1.0));
}
