# MagicMediaMasher
A tool to automate audio media file management - Normalize audio level and add tags/coverart

This tool is a front end that utilizes ffmpeg-normalize and Music Brainz Picard.

ffmpeg-normalize will allow you to scan across a collection of files and re-render them to have a desired volume level.
Music Brainz Piczrd is a program that will collect the Album/Artist/Title info for known audio files and add the relevant data to the tags.

The tool will automatically check dependencies on launch and has 3 lights to show if those dependencies are met.

You can customize both the normalize shell script and Picard's command batch file to allow complete hands-off processing of any size collection.

You can also set the desired input and output folders for processing.
This tool is designed in JavaFX with Maven and was created using Apache-Netbeans 32.

