"""CC0 authored control CNNs. Fixed coefficients, NOT trained enhancement models."""
from pathlib import Path
import hashlib
import flatbuffers
import numpy as np
from ai_edge_litert import schema_py_generated as s

TILE = 32

def build_model(strength: float) -> bytes:
    if strength not in (0.0, 1.0):
        raise ValueError('Only the registered identity and blur controls are allowed')
    kernel = np.outer([1., 2., 1.], [1., 2., 1.]).astype(np.float32) / 16
    kernel *= strength
    kernel[1, 1] += 1 - strength
    weights = np.zeros((3, 3, 3, 3), dtype=np.float32)
    for channel in range(3):
        weights[channel, :, :, channel] = kernel
    def tensor(name, shape, buffer):
        t = s.TensorT(); t.name = name; t.shape = shape; t.type = s.TensorType.FLOAT32; t.buffer = buffer
        return t
    tensors = [tensor('synthetic_rgb_input', [1,TILE+2,TILE+2,3], 0),
               tensor('authored_fixed_control_kernel', [3,3,3,3], 1),
               tensor('zero_bias', [3], 2), tensor('control_rgb_output', [1,TILE,TILE,3], 0)]
    options = s.Conv2DOptionsT(); options.padding = s.Padding.VALID
    options.strideW = options.strideH = options.dilationWFactor = options.dilationHFactor = 1
    options.fusedActivationFunction = s.ActivationFunctionType.NONE
    op = s.OperatorT(); op.opcodeIndex = 0; op.inputs = [0,1,2]; op.outputs = [3]
    op.builtinOptionsType = s.BuiltinOptions.Conv2DOptions; op.builtinOptions = options
    graph = s.SubGraphT(); graph.tensors = tensors; graph.inputs = [0]; graph.outputs = [3]; graph.operators = [op]; graph.name = 'untrained_control_only'
    code = s.OperatorCodeT(); code.builtinCode = s.BuiltinOperator.CONV_2D; code.deprecatedBuiltinCode = code.builtinCode; code.version = 1
    buffers = []
    for data in (None, weights.tobytes(), np.zeros(3,dtype=np.float32).tobytes()):
        b = s.BufferT(); b.data = None if data is None else np.frombuffer(data,dtype=np.uint8); buffers.append(b)
    model = s.ModelT(); model.version = 3; model.operatorCodes = [code]; model.subgraphs = [graph]; model.buffers = buffers
    model.description = 'Precision Cam CC0 fixed convolution control; no trained enhancement; strength=' + str(strength)
    builder = flatbuffers.Builder(2048); builder.Finish(model.Pack(builder), file_identifier=b'TFL3')
    return bytes(builder.Output())

if __name__ == '__main__':
    for strength in (0.0, 1.0):
        data = build_model(strength)
        print(strength, len(data), hashlib.sha256(data).hexdigest())
