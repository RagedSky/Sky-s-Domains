#!/usr/bin/env python3
"""Writes the data-driven post effect chains that have many near-identical passes:
bloom (three strengths) and the per-domain colour grades.

Usage: python3 tools/generate_post_effects.py
Output: assets/skysdomains/post_effect/bloom*.json and grade_<domain>.json
"""
import json, os

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'skysdomains', 'post_effect')
SCREENQUAD = 'minecraft:core/screenquad'


def pass_(fragment, inputs, output, uniforms=None):
    p = {'vertex_shader': SCREENQUAD, 'fragment_shader': fragment,
         'inputs': [{'sampler_name': n, 'target': t, 'bilinear': True} for n, t in inputs],
         'output': output}
    if uniforms:
        p['uniforms'] = {block: [{'name': k, 'type': ('float' if isinstance(v, float) else 'vec2' if len(v) == 2 else 'vec4'), 'value': v}
                                 for k, v in values] for block, values in uniforms.items()}
    return p


def blit(src, dst):
    return pass_('minecraft:post/blit', [('In', src)], dst, {'BlitConfig': [('ColorModulate', [1.0, 1.0, 1.0, 1.0])]})


def gauss(src, dst, direction, scale):
    return pass_('skysdomains:post/gauss', [('In', src)], dst, {'GaussConfig': [('Dir', direction), ('Scale', scale), ('Pad', 0.0)]})


def bloom(name, threshold, knee, boost, strength, wide, saturation=1.15):
    """Bright pass into a fixed 960x540 target, three blurred mips (960/480/240), additive combine."""
    targets = {'swap': {}}
    sizes = {'b': (960, 540), 'c': (480, 270), 'd': (240, 135)}
    for key, (w, h) in sizes.items():
        targets[key + '0'] = {'width': w, 'height': h}
        targets[key + '1'] = {'width': w, 'height': h}
    passes = [pass_('skysdomains:post/bloom_bright', [('In', 'minecraft:main')], 'b0',
                    {'BloomConfig': [('Threshold', threshold), ('Knee', knee), ('Boost', boost), ('Saturation', saturation)]})]
    passes += [gauss('b0', 'b1', [1.0, 0.0], 1.0), gauss('b1', 'b0', [0.0, 1.0], 1.0)]
    passes += [blit('b0', 'c0'), gauss('c0', 'c1', [1.0, 0.0], 1.3), gauss('c1', 'c0', [0.0, 1.0], 1.3)]
    passes += [blit('c0', 'd0'), gauss('d0', 'd1', [1.0, 0.0], 1.6), gauss('d1', 'd0', [0.0, 1.0], 1.6)]
    passes.append(pass_('skysdomains:post/bloom_combine', [('In', 'minecraft:main'), ('B0', 'b0'), ('B1', 'c0'), ('B2', 'd0')], 'swap',
                        {'CombineConfig': [('Strength', strength), ('Wide', wide), ('Rolloff', 2.5), ('Pad', 0.0)]}))
    passes.append(blit('swap', 'minecraft:main'))
    write(name, {'targets': targets, 'passes': passes})


def grade(name, tint, shadow, highlight, saturation, contrast, gamma, vignette, exposure, grain, lift):
    chain = {'targets': {'swap': {}}, 'passes': [
        pass_('skysdomains:post/grade', [('In', 'minecraft:main')], 'swap', {'GradeConfig': [
            ('Tint', tint + [1.0]), ('ShadowTint', shadow), ('HighlightTint', highlight),
            ('Params', [saturation, contrast, gamma, vignette]), ('Params2', [exposure, grain, lift, 0.0])]}),
        blit('swap', 'minecraft:main')]}
    write(name, chain)


def write(name, data):
    os.makedirs(OUT, exist_ok=True)
    with open(os.path.join(OUT, name + '.json'), 'w') as fh:
        json.dump(data, fh, indent=2)
        fh.write('\n')
    print('wrote', name)


if __name__ == '__main__':
    bloom('bloom_soft', threshold=0.74, knee=0.5, boost=1.0, strength=0.55, wide=0.9)
    bloom('bloom', threshold=0.64, knee=0.5, boost=1.1, strength=0.85, wide=1.1)
    bloom('bloom_strong', threshold=0.52, knee=0.6, boost=1.25, strength=1.25, wide=1.4)
    #                     tint              shadow rgb + strength       highlight rgb + strength     sat   con   gam  vig   exp   grain  lift
    grade('grade_frost_vault',         [0.90, 0.97, 1.08], [0.00, 0.08, 0.22, 0.35], [0.96, 1.00, 1.06, 0.50], 0.62, 1.12, 1.00, 0.35, 1.00, 0.020, 0.30)
    grade('grade_umbral_sea',          [0.84, 0.82, 1.00], [0.10, 0.04, 0.22, 0.50], [0.90, 0.88, 1.05, 0.40], 0.35, 1.22, 1.02, 0.60, 0.92, 0.045, 0.60)
    grade('grade_glass_heaven',        [1.00, 1.02, 1.05], [0.04, 0.06, 0.10, 0.20], [1.08, 1.08, 1.12, 0.60], 0.88, 1.04, 0.96, 0.18, 1.08, 0.010, 0.35)
    grade('grade_ember_garden',        [1.10, 0.95, 0.84], [0.12, 0.00, 0.00, 0.30], [1.12, 0.92, 0.70, 0.60], 1.15, 1.15, 1.00, 0.45, 1.02, 0.030, 0.00)
    grade('grade_stasis',              [1.06, 1.00, 0.88], [0.06, 0.04, 0.00, 0.25], [1.05, 1.00, 0.90, 0.40], 0.50, 1.26, 0.95, 0.50, 1.00, 0.050, 0.10)
    grade('grade_structural_collapse', [0.92, 0.92, 1.06], [0.00, 0.00, 0.12, 0.30], [1.00, 1.00, 1.08, 0.40], 0.80, 1.20, 1.00, 0.55, 0.98, 0.030, 0.00)
