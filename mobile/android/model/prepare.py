"""Repack the pinned MobileNet V1 FlatBuffer into sequential float weights, without third-party tools."""
import hashlib
from pathlib import Path
import struct
import sys
import tarfile

source = Path(sys.argv[1])
if hashlib.sha256(source.read_bytes()).hexdigest() != "fb01b76ca1fb053e5f98d297e21c6c53d0d9f6a8b02ad2e88ac22b33b2adf729":
    sys.exit("Unexpected MobileNet archive")
with tarfile.open(source) as archive:
    data = archive.extractfile("./mobilenet_v1_0.5_160.tflite").read()
if hashlib.sha256(data).hexdigest() != "f3a33bb84581b02e0a966e7183c9a297dff7e1476103664b94d59d1c2a3705b0":
    sys.exit("Unexpected MobileNet model")

def integer(offset):
    return struct.unpack_from("<i",data,offset)[0]

def field(table,index):
    vtable = table - integer(table)
    start = vtable + 4 + 2 * index
    if start >= vtable + struct.unpack_from("<H",data,vtable)[0]:
        return 0
    rel = struct.unpack_from("<H",data,start)[0]
    return table + rel if rel else 0

def vector(table,index):
    base = field(table,index)
    if base == 0:
        return 0,0
    base += integer(base)
    return base+4,integer(base)

def ints(table,index):
    pos,size = vector(table,index)
    return struct.unpack_from(f"<{size}i",data,pos)

def tables(table,index):
    pos,size = vector(table,index)
    return [p+integer(p) for p in range(pos,pos+size*4,4)]

model = integer(0)
graph, = tables(model,2)
buffers = tables(model,4)
tensors = tables(graph,0)
ops = tables(graph,3)

weights = bytearray()
for op in ops:
    inputs = ints(op,1)
    if len(inputs) == 3:
        for index in inputs[1:]:
            buffer = buffers[integer(field(tensors[index],2))]
            pos,length = vector(buffer,0)
            weights += data[pos:pos+length]

dest = Path(__file__).resolve().parents[1] / "app/src/main/assets/mobilenet.weights"
if hashlib.sha256(weights).hexdigest() != "747398037cd4478398b52d88201a3120f5467d8d1a7f3466406797fb6edea9b3":
    sys.exit("Unexpected weights")
dest.write_bytes(weights)
