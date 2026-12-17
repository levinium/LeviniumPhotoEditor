# ONNX Runtime's native code finds its Java classes, fields and methods by name
# (OnnxTensor, TensorInfo and others), and the AAR ships no keep rules of its own.
-keep class ai.onnxruntime.** { *; }
