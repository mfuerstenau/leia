package io.github.mfuerstenau.leia.client.update;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.protocol.app.update.UpdateCheckChoice;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UpdateSettingTest {

    @TempDir
    Path dir;

    @Test
    void isUnsetWithoutAFile() {
        UpdateSetting setting =
                new UpdateSetting(List.of(dir.resolve("user/update-check")), dir.resolve("user/update-check"));

        assertThat(setting.choice()).isEqualTo(UpdateCheckChoice.UNSET);
        assertThat(setting.canSave()).isTrue();
    }

    @Test
    void savesEitherAnswer() {
        Path file = dir.resolve("user/update-check");
        UpdateSetting setting = new UpdateSetting(List.of(file), file);

        setting.save(true);
        assertThat(setting.choice()).isEqualTo(UpdateCheckChoice.ON);
        setting.save(false);
        assertThat(setting.choice()).isEqualTo(UpdateCheckChoice.OFF);
        assertThat(dir.resolve("user")).isDirectoryNotContaining("glob:**.tmp");
    }

    @Test
    void theUsersFileBeatsTheSystems() throws IOException {
        Path user = dir.resolve("user/update-check");
        Path system = dir.resolve("system/update-check");
        Files.createDirectories(system.getParent());
        Files.writeString(system, "no\n");
        UpdateSetting setting = new UpdateSetting(List.of(user, system), user);

        assertThat(setting.choice()).isEqualTo(UpdateCheckChoice.OFF);
        setting.save(true);
        assertThat(setting.choice()).isEqualTo(UpdateCheckChoice.ON);
    }

    @Test
    void aFileOfNeitherAnswerIsPassedOver() throws IOException {
        Path user = dir.resolve("update-check");
        Files.writeString(user, "maybe\n");

        assertThat(new UpdateSetting(List.of(user), user).choice()).isEqualTo(UpdateCheckChoice.UNSET);
    }

    @Test
    void savesNothingWithoutAFolder() {
        UpdateSetting setting = UpdateSetting.none();

        setting.save(true);
        assertThat(setting.canSave()).isFalse();
        assertThat(setting.choice()).isEqualTo(UpdateCheckChoice.UNSET);
    }

    @Test
    void aFailedWriteIsNoError() throws IOException {
        Path blocker = dir.resolve("blocker");
        Files.writeString(blocker, "a file where a folder should be");
        Path file = blocker.resolve("update-check");
        UpdateSetting setting = new UpdateSetting(List.of(file), file);

        setting.save(true);
        assertThat(setting.choice()).isEqualTo(UpdateCheckChoice.UNSET);
    }
}
