package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ProjectTest {

    @Test
    void onlyABuildingThatNeverBeganCanBeHopeless() {
        Project project = new Project(null, 1);
        assertFalse(project.isHopeless());
        project.refused = Project.HOPELESS;
        assertTrue(project.isHopeless());
        project.refused = 0;
        assertFalse(project.isHopeless());
    }
}
