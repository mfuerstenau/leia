package io.github.mfuerstenau.leia.lucene10.convert;

import io.github.mfuerstenau.leia.runtime.SegmentSource;
import io.github.mfuerstenau.leia.runtime.Writer;
import io.github.mfuerstenau.leia.runtime.support.WriteTracker;
import java.io.IOException;
import org.apache.lucene.codecs.PointsReader;
import org.apache.lucene.index.FieldInfo;
import org.apache.lucene.index.FieldInfos;
import org.apache.lucene.index.PointValues;
import org.jspecify.annotations.Nullable;

/**
 * The points of a source segment as Lucene 10's {@link PointsReader}: a tree of one leaf, which the
 * points writer, merging a reader that isn't its own format, visits whole and builds its BKD tree
 * from.
 */
final class BridgePoints extends PointsReader {

    private final SegmentSource source;
    private final FieldInfos infos;
    private final WriteTracker tracker;

    BridgePoints(SegmentSource source, FieldInfos infos, WriteTracker tracker) {
        this.source = source;
        this.infos = infos;
        this.tracker = tracker;
    }

    @Override
    public @Nullable PointValues getValues(String field) throws IOException {
        FieldInfo info = infos.fieldInfo(field);
        if (info == null || info.getPointDimensionCount() == 0) {
            return null;
        }
        SegmentSource.PointsSource points = source.points(field);
        return points == null ? null : new Values(info, points);
    }

    @Override
    public void checkIntegrity() {
        // The source checked what it read.
    }

    @Override
    public void close() {
        // The source belongs to its index.
    }

    private final class Values extends PointValues {
        private final FieldInfo info;
        private final SegmentSource.PointsSource points;

        Values(FieldInfo info, SegmentSource.PointsSource points) {
            this.info = info;
            this.points = points;
        }

        @Override
        public PointTree getPointTree() {
            return new Leaf();
        }

        @Override
        public byte[] getMinPackedValue() {
            return points.minPackedValue();
        }

        @Override
        public byte[] getMaxPackedValue() {
            return points.maxPackedValue();
        }

        @Override
        public int getNumDimensions() {
            return info.getPointDimensionCount();
        }

        @Override
        public int getNumIndexDimensions() {
            return info.getPointIndexDimensionCount();
        }

        @Override
        public int getBytesPerDimension() {
            return info.getPointNumBytes();
        }

        @Override
        public long size() {
            return points.size();
        }

        @Override
        public int getDocCount() {
            return points.docCount();
        }

        /** The whole field as one leaf. */
        private final class Leaf implements PointTree {
            @Override
            public PointTree clone() {
                return new Leaf();
            }

            @Override
            public boolean moveToChild() {
                return false;
            }

            @Override
            public boolean moveToSibling() {
                return false;
            }

            @Override
            public boolean moveToParent() {
                return false;
            }

            @Override
            public byte[] getMinPackedValue() {
                return points.minPackedValue();
            }

            @Override
            public byte[] getMaxPackedValue() {
                return points.maxPackedValue();
            }

            @Override
            public long size() {
                return points.size();
            }

            @Override
            public void visitDocIDs(IntersectVisitor visitor) throws IOException {
                points.visit((doc, value) -> {
                    tracker.step(Writer.Phase.POINTS);
                    visitor.visit(doc);
                });
            }

            @Override
            public void visitDocValues(IntersectVisitor visitor) throws IOException {
                points.visit((doc, value) -> {
                    tracker.step(Writer.Phase.POINTS);
                    visitor.visit(doc, value);
                });
            }
        }
    }
}
